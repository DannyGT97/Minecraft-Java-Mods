package com.dannygt97.treechopper.tree;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gameevent.GameEvent;
import org.jspecify.annotations.Nullable;

// Chopping a log while sneaking with an axe fells the connected logs above the cut and their attached leaf canopy.
public class FellingHandler {
	// Generous but bounded, so an enormous mega-tree (or a forest of touching logs) can't become
	// a lag/performance exploit from one right-click.
	private static final int MAX_LOGS = 512;
	private static final int MAX_LEAVES = 1024;
	private static final int MAX_TREE_DECORATIONS = 1024;
	private static final int MAX_NETHER_CANOPY = 2048;
	private static final int MAX_ORPHAN_GROUP = 200;
	// Deeper than any branch hangs, so a column of logs this tall is a trunk.
	private static final int MAX_TRUNK_COLUMN = 64;
	private static final float[] NETHER_FUNGUS_DROP_CHANCES = {0.05F, 0.0625F, 0.083333336F, 0.1F};
	private static final RandomSource RANDOM = RandomSource.create();
	// Saplings wait this long (half a second) before being planted so the swing that just felled the
	// tree can't hit them.
	private static final int SAPLING_DELAY_TICKS = 10;
	// Every block broken the vanilla way plays its own break sound and particles, and a whole tree
	// breaking at once stacks hundreds of them into one deafening burst. Only a handful of blocks,
	// spread evenly over the tree, play them; the rest are removed silently.
	private static final int MAX_LOG_EFFECTS = 8;
	private static final int MAX_LEAF_EFFECTS = 4;
	private static final List<PendingSapling> PENDING_SAPLINGS = new ArrayList<>();
	private static final Map<UUID, Boolean> AUTO_SAPLING_PREFERENCES = new HashMap<>();
	private static long tickCounter;

	public static void setAutoSaplingPreference(final UUID playerId, final boolean enabled) {
		AUTO_SAPLING_PREFERENCES.put(playerId, enabled);
	}

	public static void clearAutoSaplingPreference(final UUID playerId) {
		AUTO_SAPLING_PREFERENCES.remove(playerId);
	}

	public static void init() {
		PlayerBlockBreakEvents.AFTER.register(FellingHandler::onBlockBroken);
		ServerTickEvents.END_SERVER_TICK.register(server -> tickSaplings());
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> PENDING_SAPLINGS.clear());
	}

	private static void onBlockBroken(
		final Level level, final Player player, final BlockPos pos, final BlockState state, final BlockEntity blockEntity
	) {
		if (!(level instanceof ServerLevel serverLevel)) {
			return;
		}

		// Housekeeping that must run whatever the settings are: a block that is gone is no longer
		// "placed by a player", so a tree that later grows on the same spot is natural again. A log
		// the player placed is never the start of a felling - it is part of a build, not a tree.
		boolean playerPlaced = PlayerPlacedBlocks.shouldTrack(state) && PlayerPlacedBlocks.isPlaced(serverLevel, pos);
		if (playerPlaced) {
			PlayerPlacedBlocks.unmark(serverLevel, pos);
		}

		ItemStack held = player.getMainHandItem();
		if (playerPlaced || !TreeChopperConfig.isEnabled() || !state.is(BlockTags.LOGS)
			|| (!TreeChopperConfig.isAllowWithoutSneaking() && !player.isShiftKeyDown())
			|| !held.is(ItemTags.AXES)) {
			return;
		}

		Block logBlock = state.getBlock();
		boolean nether = isNetherWood(logBlock);
		if (nether && !TreeChopperConfig.isNetherFellingEnabled()) {
			return;
		}
		NetherStemFootprint netherFootprint = nether ? findNetherStemFootprint(serverLevel, pos, logBlock) : null;
		if (netherFootprint != null && netherFootprint.thick()) {
			// Naturally generated huge fungi sometimes have a 3x3 stem footprint. Wait until every
			// support in this layer is cut, so breaking one column cannot detach the other columns.
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					BlockPos support = new BlockPos(netherFootprint.centerX() + dx, pos.getY(), netherFootprint.centerZ() + dz);
					if (!support.equals(pos) && isNaturalLog(serverLevel, support, logBlock)) {
						return;
					}
				}
			}
		}

		// A thick multi-log trunk (dark oak/pale oak's 2x2 base, a mega spruce/jungle trunk grown
		// from 4 saplings) still has another log of the same type standing right beside this one
		// at the exact same height while any of its other base logs remain - don't fell yet in
		// that case, so a thick trunk is only felled once that layer is cleared. Only the log that
		// finally clears that whole layer (no matching neighbor left at this height) triggers the
		// fell. A normal single-wide trunk never has a same-height neighbor at all, so this never
		// holds back felling for the common case. Logs the player placed next to the trunk don't
		// count - they are not part of the tree. Both logs must belong to a vertical column: the
		// horizontal arms of a poplar's branches (or any sideways branch) sit beside other logs of
		// their own tree without being a thick trunk, and holding back there would leave the rest
		// of the arm hanging in the air.
		if (isInVerticalColumn(serverLevel, pos, logBlock)) {
			for (Direction dir : Direction.Plane.HORIZONTAL) {
				BlockPos neighborPos = pos.relative(dir);
				BlockState neighbor = serverLevel.getBlockState(neighborPos);
				if (neighbor.is(BlockTags.LOGS) && sameWoodFamily(logBlock, neighbor.getBlock())
					&& !PlayerPlacedBlocks.isPlaced(serverLevel, neighborPos)
					&& isInVerticalColumn(serverLevel, neighborPos, logBlock)) {
					return;
				}
			}
		}
		// The same goes for a thick trunk cleared from two opposite corners: its last base log is
		// only diagonal to this one, and it is told apart from a separate tree standing diagonally
		// beside this one by the trunk joining both of them right above.
		for (int dx = -1; dx <= 1; dx += 2) {
			for (int dz = -1; dz <= 1; dz += 2) {
				if (isNaturalLog(serverLevel, pos.offset(dx, 0, dz), logBlock)
					&& (isNaturalLog(serverLevel, pos.offset(dx, 1, 0), logBlock) || isNaturalLog(serverLevel, pos.offset(0, 1, dz), logBlock))) {
					return;
				}
			}
		}

		// This is the AFTER event - `pos` is already air by the time we get here, so it can't be
		// used as a BFS seed itself (it would just fail the "is this block a log" match). Seed
		// with its neighbors instead; only the rest of the connected tree is ours to break here.
		// Many trees place logs only diagonally to each other: a big oak's or mega jungle's branches
		// are drawn as slanted lines, a dark/pale oak hangs branch columns off the corners of its
		// trunk, acacia bends sideways. Logs therefore connect through all 26 neighbors, and a log
		// standing on the ground on its own (a tree growing right beside this one) is left out, so
		// two touching trees aren't felled together. Mangrove keeps its own rule: it can lean from
		// one level to the next, so only vertical diagonals count there, and its trunks stand in
		// water and on roots instead of on the ground.
		// The `p.getY() >= pos.getY()` guard is what makes this a directional felling instead of
		// destroying the whole tree regardless of cut height: chopping partway up a thick
		// multi-log trunk (dark oak/pale oak's 2x2 base) should only take down what's above the
		// cut, leaving the stump below standing, exactly like chopping a real tree.
		// Logs the player placed are skipped outright, so a log house or tree house touching the
		// trunk is never pulled into the fell (nor is anything only reachable through it).
		Set<BlockPos> logs = new HashSet<>();
		MangroveNeighbors mangroveNeighbors = isMangrove(logBlock) ? scanOtherMangroveTrunks(serverLevel, pos, logBlock) : null;
		floodFillLogs(serverLevel, logs, pos, logBlock, netherFootprint, mangroveNeighbors);

		// Only a real tree gets felled: it must carry a natural canopy (leaves that vanilla itself
		// would decay, i.e. not the persistent ones a player places; wart blocks/shroomlight for
		// the nether). Log cabins from worlds that predate this mod, village houses and bare
		// pillars have none, so they are left alone even when nothing is recorded for them.
		Set<BlockPos> canopy;
		if (nether) {
			canopy = collectNetherCanopy(serverLevel, pos, logBlock, netherFootprint);
		} else {
			canopy = collectLeaves(serverLevel, logs, pos);
			canopy.addAll(collectTreeDecorations(serverLevel, logBlock, pos, logs, canopy, mangroveNeighbors));
		}
		if (canopy.isEmpty()) {
			return;
		}

		// A log below the cut that was held up only by the logs being felled (a leaning mangrove or
		// acacia branch, a root-side log) would be left hanging in the air; it goes with the tree.
		// Nether fungus stems are generated as vertical columns (sometimes a 3x3 support footprint).
		// Searching around the hat is unsafe: adjacent hats can touch, and would pull other trees' stems in.
		Set<BlockPos> orphans = nether ? Set.of() : collectOrphanLogs(serverLevel, logs, canopy, pos, logBlock);
		if (!orphans.isEmpty()) {
			logs.addAll(orphans);
			if (!nether) {
				// The canopy of a branch that was left hanging goes with it.
				canopy.addAll(collectLeaves(serverLevel, orphans, pos));
			}
		}

		// Nothing is dropped for a creative player, same as breaking blocks by hand.
		boolean drop = !player.isCreative();
		int logIndex = 0;
		int logStep = effectStep(logs.size(), MAX_LOG_EFFECTS);
		for (BlockPos logPos : logs) {
			destroyBlock(serverLevel, logPos, drop, player, logIndex++ % logStep == 0);
			held.hurtAndBreak(1, player, InteractionHand.MAIN_HAND);
		}
		if (nether) {
			removeNetherCanopy(serverLevel, held, canopy);
		} else {
			int leafIndex = 0;
			int leafStep = effectStep(canopy.size(), MAX_LEAF_EFFECTS);
			for (BlockPos leafPos : canopy) {
				destroyBlock(serverLevel, leafPos, drop, player, leafIndex++ % leafStep == 0);
			}
		}

		if (AUTO_SAPLING_PREFERENCES.getOrDefault(player.getUUID(), TreeChopperConfig.isAutoSaplingPlacement())) {
			replant(serverLevel, player, logBlock, pos, logs);
		}
	}

	// Breadth-first flood fill outward from `seeds`, adding every reachable position matching
	// `matches`. `includeDiagonals` scans all 26 neighbors instead of just the 6 face-adjacent ones.
	private static void floodFill(
		final ServerLevel level, final Set<BlockPos> found, final Iterable<BlockPos> seeds, final Predicate<BlockPos> matches,
		final boolean includeDiagonals, final int cap
	) {
		Deque<BlockPos> queue = new ArrayDeque<>();
		for (BlockPos seed : seeds) {
			if (found.size() < cap && !found.contains(seed) && matches.test(seed)) {
				found.add(seed);
				queue.add(seed);
			}
		}

		while (!queue.isEmpty() && found.size() < cap) {
			BlockPos current = queue.poll();
			for (BlockPos neighbor : neighborsOf(current, includeDiagonals)) {
				if (found.size() >= cap || found.contains(neighbor) || !matches.test(neighbor)) {
					continue;
				}
				found.add(neighbor);
				queue.add(neighbor);
			}
		}
	}

	private static List<BlockPos> neighborsOf(final BlockPos pos, final boolean includeDiagonals) {
		if (!includeDiagonals) {
			List<BlockPos> result = new ArrayList<>(6);
			for (Direction dir : Direction.values()) {
				result.add(pos.relative(dir));
			}
			return result;
		}

		List<BlockPos> result = new ArrayList<>(26);
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (dx == 0 && dy == 0 && dz == 0) {
						continue;
					}
					result.add(pos.offset(dx, dy, dz));
				}
			}
		}
		return result;
	}

	// HugeFungusFeature generates either a one-block stem or a 3x3 stem whose center and four
	// cardinal columns repeat vertically (the four corners are occasional). The cut block is
	// already gone in the AFTER event, so recognize that repeated cross in nearby stem layers.
	private static NetherStemFootprint findNetherStemFootprint(
		final ServerLevel level, final BlockPos origin, final Block logBlock
	) {
		int[][] cross = {{0, 0}, {-1, 0}, {1, 0}, {0, -1}, {0, 1}};
		NetherStemFootprint best = null;
		int bestScore = 0;
		int bestDistance = Integer.MAX_VALUE;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				int centerX = origin.getX() + dx;
				int centerZ = origin.getZ() + dz;
				int score = 0;
				int strongLayers = 0;
				for (int dy = -8; dy <= 8; dy++) {
					int y = origin.getY() + dy;
					if (y == origin.getY()) continue;
					int layer = 0;
					for (int[] offset : cross) {
						BlockPos sample = new BlockPos(centerX + offset[0], y, centerZ + offset[1]);
						if (level.isLoaded(sample) && isNaturalLog(level, sample, logBlock)) layer++;
					}
					score += layer;
					if (layer >= 4) strongLayers++;
				}
				int distance = Math.abs(dx) + Math.abs(dz);
				if (strongLayers >= 2 && score >= 9
					&& (score > bestScore || (score == bestScore && distance < bestDistance))) {
					best = new NetherStemFootprint(centerX, centerZ, true);
					bestScore = score;
					bestDistance = distance;
				}
			}
		}
		return best != null ? best : new NetherStemFootprint(origin.getX(), origin.getZ(), false);
	}

	private record NetherStemFootprint(int centerX, int centerZ, boolean thick) {
		boolean contains(final BlockPos pos) {
			int radius = thick ? 1 : 0;
			return Math.abs(pos.getX() - centerX) <= radius && Math.abs(pos.getZ() - centerZ) <= radius;
		}
	}

	private static void floodFillLogs(
		final ServerLevel level, final Set<BlockPos> logs, final BlockPos origin, final Block logBlock,
		final @Nullable NetherStemFootprint netherFootprint, final @Nullable MangroveNeighbors mangroveNeighbors
	) {
		if (mangroveNeighbors != null) {
			collectMangroveLogs(level, logs, origin, logBlock, mangroveNeighbors);
			return;
		}
		if (netherFootprint != null) {
			// A fungus stem can have wart blocks or a gap between stem segments. Its known footprint
			// is a safer ownership boundary than connectivity, so collect every natural stem above
			// the cut within those columns, including segments that are not touching each other.
			int radius = netherFootprint.thick() ? 1 : 0;
			for (int dx = -radius; dx <= radius && logs.size() < MAX_LOGS; dx++) {
				for (int dz = -radius; dz <= radius && logs.size() < MAX_LOGS; dz++) {
					for (int y = origin.getY(); y <= origin.getY() + MAX_TRUNK_COLUMN && logs.size() < MAX_LOGS; y++) {
						BlockPos candidate = new BlockPos(netherFootprint.centerX() + dx, y, netherFootprint.centerZ() + dz);
						if (level.isLoaded(candidate) && isTrunkBlock(level, candidate, logBlock)) logs.add(candidate);
					}
				}
			}
			return;
		}

		Map<BlockPos, Boolean> standsAlone = new HashMap<>();
		Deque<BlockPos> queue = new ArrayDeque<>();
		Predicate<BlockPos> matches = p -> p.getY() >= origin.getY() && isTrunkBlock(level, p, logBlock)
			&& !standsAlone.computeIfAbsent(p, q -> standsOnTheGround(level, q, origin, logBlock));
		for (BlockPos seed : logNeighborsOf(origin, false, false)) {
			if (logs.size() >= MAX_LOGS) break;
			if (matches.test(seed) && logs.add(seed)) queue.add(seed);
		}
		while (!queue.isEmpty() && logs.size() < MAX_LOGS) {
			for (BlockPos neighbor : logNeighborsOf(queue.remove(), false, false)) {
				if (logs.size() >= MAX_LOGS) break;
				if (matches.test(neighbor) && logs.add(neighbor)) queue.add(neighbor);
			}
		}
	}

	// Logs of the same tree that stay behind below the cut but would float once the felled logs are
	// gone: connected to the cut only, with nothing under any of them. Each group of leftover logs is
	// followed (up to a size that no stump reaches) and kept when any of its logs rests on something
	// solid; only a group with nothing under it at all is added to the felling.
	private static Set<BlockPos> collectOrphanLogs(
		final ServerLevel level, final Set<BlockPos> felled, final Set<BlockPos> canopy, final BlockPos origin, final Block logBlock
	) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(logBlock);
		String family = id.getNamespace().equals("minecraft") ? woodFamily(id.getPath()) : "";
		boolean mangrove = family.equals("mangrove");
		Predicate<BlockPos> candidate = p -> !felled.contains(p) && !p.equals(origin) && isTrunkBlock(level, p, logBlock);

		Set<BlockPos> orphans = new HashSet<>();
		Set<BlockPos> visited = new HashSet<>();
		List<BlockPos> starts = new ArrayList<>(logNeighborsOf(origin, mangrove, false));
		for (BlockPos log : felled) {
			starts.addAll(logNeighborsOf(log, mangrove, false));
		}
		for (BlockPos removed : canopy) {
			starts.addAll(neighborsOf(removed, true));
		}
		for (BlockPos start : starts) {
			if (visited.contains(start) || !candidate.test(start)) {
				continue;
			}
			Set<BlockPos> group = new HashSet<>();
			Deque<BlockPos> queue = new ArrayDeque<>();
			group.add(start);
			queue.add(start);
			visited.add(start);
			while (!queue.isEmpty() && group.size() <= MAX_ORPHAN_GROUP) {
				BlockPos current = queue.poll();
				for (BlockPos next : logNeighborsOf(current, mangrove, false)) {
					if (candidate.test(next) && group.add(next)) {
						visited.add(next);
						queue.add(next);
					}
				}
			}
			// The group is held up if any of its logs rests on something solid that is not one of its
			// own logs and is not about to be removed with the tree (roots and leaves hold nothing up).
			boolean supported = false;
			for (BlockPos member : group) {
				BlockPos belowPos = member.below();
				BlockState below = level.getBlockState(belowPos);
				if (!group.contains(belowPos) && !below.is(Blocks.SHELF_MUSHROOM) && !below.isAir() && !(below.getBlock() instanceof LiquidBlock)
					&& !below.is(BlockTags.LEAVES) && !canopy.contains(belowPos) && !felled.contains(belowPos)) {
					supported = true;
					break;
				}
			}
			if (!supported && group.size() <= MAX_ORPHAN_GROUP) {
				orphans.addAll(group);
			}
		}
		return orphans;
	}

	private static List<BlockPos> logNeighborsOf(final BlockPos pos, final boolean mangrove, final boolean nether) {
		if (nether) return neighborsOf(pos, false);
		if (!mangrove) return neighborsOf(pos, true);
		List<BlockPos> result = new ArrayList<>(18);
		for (Direction dir : Direction.values()) result.add(pos.relative(dir));
		for (int dy : new int[] {-1, 1}) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (dx != 0 || dz != 0) result.add(pos.offset(dx, dy, dz));
				}
			}
		}
		return result;
	}

	// Whether a natural log of the same family stands right above or below `pos` (which may itself be
	// air already): a log in a vertical column is part of a trunk, not of a sideways branch arm.
	private static boolean isInVerticalColumn(final ServerLevel level, final BlockPos pos, final Block logBlock) {
		return isNaturalLog(level, pos.above(), logBlock) || isNaturalLog(level, pos.below(), logBlock);
	}

	// A solid block a log can really rest on: not air, fluid, leaves, a beehive the tree grew under its
	// branch, a replaceable plant, nor a shelf mushroom hanging from the tree itself.
	private static boolean isGround(final BlockState ground) {
		return !ground.isAir() && ground.getFluidState().isEmpty() && !ground.is(BlockTags.LEAVES) && !ground.is(BlockTags.BEEHIVES)
			&& !ground.is(Blocks.SHELF_MUSHROOM) && !ground.canBeReplaced();
	}

	private static boolean isNaturalLog(final ServerLevel level, final BlockPos pos, final Block logBlock) {
		BlockState state = level.getBlockState(pos);
		return state.is(BlockTags.LOGS) && sameWoodFamily(logBlock, state.getBlock()) && !PlayerPlacedBlocks.isPlaced(level, pos);
	}

	// A natural log of the tree, or the creaking heart a pale oak grows inside its trunk: it is
	// felled with the trunk instead of being left floating where the trunk stood.
	private static boolean isTrunkBlock(final ServerLevel level, final BlockPos pos, final Block logBlock) {
		if (isNaturalLog(level, pos, logBlock)) return true;
		return level.getBlockState(pos).is(Blocks.CREAKING_HEART) && isPaleOak(logBlock) && !PlayerPlacedBlocks.isPlaced(level, pos);
	}

	private static boolean isPaleOak(final Block logBlock) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(logBlock);
		return id.getNamespace().equals("minecraft") && woodFamily(id.getPath()).equals("pale_oak");
	}

	// Whether the column of trunk blocks `candidate` belongs to goes down to the ground on its own,
	// which makes it the trunk of another tree (or a fallen log) next to this one rather than one of
	// this tree's branches - those hang in the air, or rest on the trunk just cut or on the bee nest
	// the tree grew under its branch. The column of the cut itself is always part of the tree.
	private static boolean standsOnTheGround(final ServerLevel level, final BlockPos candidate, final BlockPos origin, final Block logBlock) {
		if (candidate.getX() == origin.getX() && candidate.getZ() == origin.getZ()) return false;
		BlockPos below = candidate.below();
		for (int depth = 0; isTrunkBlock(level, below, logBlock); depth++) {
			if (depth >= MAX_TRUNK_COLUMN) return true;
			below = below.below();
		}
		return isGround(level.getBlockState(below));
	}

	private static boolean isMangrove(final Block logBlock) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(logBlock);
		return id.getNamespace().equals("minecraft") && woodFamily(id.getPath()).equals("mangrove");
	}

	// How far around the cut other mangrove trunks are looked for; the branches and roots of one
	// tree reach about this far, so nothing beyond can be contested by another tree.
	private static final int MANGROVE_SCAN_RADIUS = 14;
	private static final int MANGROVE_ROOT_RADIUS = 9;

	// The trunks of the other mangrove trees around the cut. A mangrove trunk is one straight column
	// of logs (its branches climb a block per step sideways, so they never stack three logs in a
	// column), which makes any column holding a run of three or more logs another tree's trunk.
	// Swamps pack trees so tightly that branches, roots and leaves touch: without knowing where the
	// neighbours' trunks are, one cut would take half the swamp with it.
	private record MangroveNeighbors(Set<BlockPos> trunkLogs, List<StemColumn> columns) {}

	private static MangroveNeighbors scanOtherMangroveTrunks(final ServerLevel level, final BlockPos origin, final Block logBlock) {
		Set<BlockPos> trunkLogs = new HashSet<>();
		List<StemColumn> columns = new ArrayList<>();
		int minY = origin.getY() - 10;
		int maxY = origin.getY() + MAX_TRUNK_COLUMN;
		for (int x = origin.getX() - MANGROVE_SCAN_RADIUS; x <= origin.getX() + MANGROVE_SCAN_RADIUS; x++) {
			for (int z = origin.getZ() - MANGROVE_SCAN_RADIUS; z <= origin.getZ() + MANGROVE_SCAN_RADIUS; z++) {
				if ((x == origin.getX() && z == origin.getZ()) || !level.isLoaded(new BlockPos(x, origin.getY(), z))) continue;
				List<BlockPos> run = new ArrayList<>();
				boolean trunk = false;
				for (int y = minY; y <= maxY + 1; y++) {
					BlockPos p = new BlockPos(x, y, z);
					if (y <= maxY && isNaturalLog(level, p, logBlock)) {
						run.add(p);
						continue;
					}
					// Three logs in a column, or two standing on roots or ground (a trunk can be as short as
					// two logs). A single log on a root is not enough: the first log of a branch sits right
					// above the roots that spread around its own trunk.
					if (run.size() >= 3 || (run.size() == 2 && restsOnGround(level.getBlockState(run.get(0).below())))) {
						trunkLogs.addAll(run);
						trunk = true;
					}
					run.clear();
				}
				if (trunk) columns.add(new StemColumn(x, z));
			}
		}
		return new MangroveNeighbors(trunkLogs, columns);
	}

	private static boolean restsOnGround(final BlockState below) {
		return below.is(Blocks.MANGROVE_ROOTS) || below.is(Blocks.MUDDY_MANGROVE_ROOTS) || below.is(Blocks.MUD)
			|| (isGround(below) && !below.is(Blocks.MANGROVE_PROPAGULE));
	}

	// Splits the connected mangrove logs between this tree and its neighbours by who reaches them
	// first along the logs: the neighbours start from their trunks, this tree from its own trunk
	// above the cut, and a log reached at the same moment stays with the neighbour. A branch that
	// leans on another tree therefore stays with the tree it grows from.
	private static void collectMangroveLogs(
		final ServerLevel level, final Set<BlockPos> logs, final BlockPos origin, final Block logBlock, final MangroveNeighbors neighbors
	) {
		Map<BlockPos, Boolean> ours = new HashMap<>();
		Deque<BlockPos> queue = new ArrayDeque<>();
		for (BlockPos other : neighbors.trunkLogs()) {
			ours.put(other, false);
			queue.add(other);
		}
		List<BlockPos> sources = new ArrayList<>();
		for (int y = origin.getY() + 1; y <= origin.getY() + MAX_TRUNK_COLUMN; y++) {
			BlockPos column = new BlockPos(origin.getX(), y, origin.getZ());
			if (!isTrunkBlock(level, column, logBlock)) break;
			sources.add(column);
		}
		for (BlockPos seed : logNeighborsOf(origin, true, false)) {
			if (seed.getY() >= origin.getY() && isTrunkBlock(level, seed, logBlock)) sources.add(seed);
		}
		for (BlockPos source : sources) {
			if (ours.putIfAbsent(source, true) == null) queue.add(source);
		}

		while (!queue.isEmpty()) {
			BlockPos current = queue.remove();
			boolean owner = ours.get(current);
			for (BlockPos next : logNeighborsOf(current, true, false)) {
				if (ours.containsKey(next) || (owner && next.getY() < origin.getY())
					|| Math.abs(next.getX() - origin.getX()) > MANGROVE_SCAN_RADIUS
					|| Math.abs(next.getZ() - origin.getZ()) > MANGROVE_SCAN_RADIUS
					|| !level.isLoaded(next) || !isTrunkBlock(level, next, logBlock)) {
					continue;
				}
				ours.put(next, owner);
				queue.add(next);
			}
		}
		for (Map.Entry<BlockPos, Boolean> entry : ours.entrySet()) {
			if (entry.getValue() && logs.size() < MAX_LOGS) logs.add(entry.getKey());
		}
	}

	// A root belongs to the tree whose trunk is nearest to it: roots spread several blocks sideways
	// and tangle with those of the neighbouring trees.
	private static boolean ownsMangroveRoot(final BlockPos root, final BlockPos origin, final MangroveNeighbors neighbors) {
		int dx = root.getX() - origin.getX();
		int dz = root.getZ() - origin.getZ();
		int own = dx * dx + dz * dz;
		if (own > MANGROVE_ROOT_RADIUS * MANGROVE_ROOT_RADIUS) return false;
		for (StemColumn other : neighbors.columns()) {
			int ox = root.getX() - other.x();
			int oz = root.getZ() - other.z();
			if (ox * ox + oz * oz <= own) return false;
		}
		return true;
	}

	// Follow vanilla's leaf-support distance from the selected logs instead of scanning a fixed
	// radius. The computed distance from this tree may be shorter than a stale leaf distance, so
	// accept those leaves while rejecting a leaf whose vanilla distance proves another tree's logs
	// are closer. This also keeps touching canopies from merging merely because their leaves touch.
	private static Set<BlockPos> collectLeaves(
		final ServerLevel level, final Set<BlockPos> logs, final BlockPos originPos
	) {
		Set<BlockPos> leaves = new HashSet<>();
		Deque<LeafNode> queue = new ArrayDeque<>();

		List<BlockPos> seeds = new ArrayList<>();
		for (BlockPos logPos : logs) {
			seeds.addAll(neighborsOf(logPos, true));
		}
		seeds.addAll(neighborsOf(originPos, true));

		for (BlockPos seed : seeds) {
			if (leaves.size() >= MAX_LEAVES || leaves.contains(seed) || seed.getY() < originPos.getY()) {
				continue;
			}
			BlockState state = level.getBlockState(seed);
			if (isNaturalLeaf(state) && LeavesBlock.getOptionalDistanceAt(state).orElse(LeavesBlock.DECAY_DISTANCE) >= 1) {
				leaves.add(seed);
				queue.add(new LeafNode(seed, 1));
			}
		}

		while (!queue.isEmpty() && leaves.size() < MAX_LEAVES) {
			LeafNode current = queue.poll();
			int nextTreeDistance = current.treeDistance() + 1;
			if (nextTreeDistance > LeavesBlock.DECAY_DISTANCE) {
				continue;
			}
			for (BlockPos neighbor : neighborsOf(current.pos(), true)) {
				if (leaves.size() >= MAX_LEAVES || leaves.contains(neighbor) || neighbor.getY() < originPos.getY()) {
					continue;
				}
				BlockState state = level.getBlockState(neighbor);
				if (!isNaturalLeaf(state)) {
					continue;
				}
				OptionalInt neighborDistance = LeavesBlock.getOptionalDistanceAt(state);
				if (neighborDistance.isPresent() && neighborDistance.getAsInt() >= nextTreeDistance) {
					leaves.add(neighbor);
					queue.add(new LeafNode(neighbor, nextTreeDistance));
				}
			}
		}
		return leaves;
	}

	// Leaves vanilla itself would decay once unsupported. Placed leaves are persistent, so a
	// player's hedge or roof touching a tree is neither felled nor mistaken for its canopy.
	private static boolean isNaturalLeaf(final BlockState state) {
		return state.is(BlockTags.LEAVES) && state.hasProperty(LeavesBlock.PERSISTENT) && !state.getValue(LeavesBlock.PERSISTENT);
	}

	// Collect blocks that hang from a canopy but aren't leaves themselves. Player-placed blocks are
	// skipped; muddy mangrove roots deliberately don't match the plain-root check.
	private static Set<BlockPos> collectTreeDecorations(
		final ServerLevel level, final Block logBlock, final BlockPos origin, final Set<BlockPos> logs, final Set<BlockPos> leaves,
		final @Nullable MangroveNeighbors mangroveNeighbors
	) {
		boolean mangrove = mangroveNeighbors != null;
		Set<BlockPos> decorations = new HashSet<>();
		List<BlockPos> seeds = new ArrayList<>();
		seeds.addAll(neighborsOf(origin, true));
		for (BlockPos log : logs) {
			seeds.addAll(neighborsOf(log, true));
		}
		for (BlockPos leaf : leaves) {
			seeds.addAll(neighborsOf(leaf, true));
		}
		floodFill(
			level, decorations, seeds,
			p -> isTreeDecoration(level.getBlockState(p), mangrove) && !PlayerPlacedBlocks.isPlaced(level, p)
				&& (mangroveNeighbors == null || !level.getBlockState(p).is(Blocks.MANGROVE_ROOTS) || ownsMangroveRoot(p, origin, mangroveNeighbors)),
			true, MAX_TREE_DECORATIONS
		);
		return decorations;
	}

	private static boolean isTreeDecoration(final BlockState state, final boolean mangrove) {
		return state.is(Blocks.VINE) || state.is(Blocks.PALE_HANGING_MOSS) || state.is(Blocks.SHELF_MUSHROOM)
			|| (mangrove && (state.is(Blocks.MANGROVE_ROOTS) || state.is(Blocks.MANGROVE_PROPAGULE)));
	}

	private record LeafNode(BlockPos pos, int treeDistance) {}

	private static boolean sameWoodFamily(final Block first, final Block second) {
		Identifier firstId = BuiltInRegistries.BLOCK.getKey(first);
		Identifier secondId = BuiltInRegistries.BLOCK.getKey(second);
		return firstId.getNamespace().equals(secondId.getNamespace()) && woodFamily(firstId.getPath()).equals(woodFamily(secondId.getPath()));
	}

	private static String woodFamily(String path) {
		if (path.startsWith("stripped_")) path = path.substring("stripped_".length());
		for (String suffix : new String[] {"_log", "_wood", "_stem", "_hyphae"}) {
			if (path.endsWith(suffix)) return path.substring(0, path.length() - suffix.length());
		}
		return path;
	}

	private static boolean isNetherWood(final Block block) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(block);
		if (!id.getNamespace().equals("minecraft")) return false;
		String family = woodFamily(id.getPath());
		return family.equals("crimson") || family.equals("warped");
	}

	// Wart blocks and shroomlight connected to the felled stems, skipping any a player placed.
	private static Set<BlockPos> collectNetherCanopy(
		final ServerLevel level, final BlockPos origin, final Block logBlock,
		final NetherStemFootprint footprint
	) {
		Set<BlockPos> canopy = new HashSet<>();
		int topY = origin.getY();
		int stemRadius = footprint.thick() ? 1 : 0;
		for (int dx = -stemRadius; dx <= stemRadius; dx++) {
			for (int dz = -stemRadius; dz <= stemRadius; dz++) {
				for (int y = origin.getY(); y <= origin.getY() + MAX_TRUNK_COLUMN; y++) {
					BlockPos candidate = new BlockPos(footprint.centerX() + dx, y, footprint.centerZ() + dz);
					if (level.isLoaded(candidate) && isTrunkBlock(level, candidate, logBlock)) topY = Math.max(topY, y);
				}
			}
		}
		Set<StemColumn> otherTrees = findOtherNetherStemColumns(level, origin, footprint, topY);
		int hatRadius = footprint.thick() ? 4 : 3;
		for (int dx = -hatRadius; dx <= hatRadius && canopy.size() < MAX_NETHER_CANOPY; dx++) {
			for (int dz = -hatRadius; dz <= hatRadius && canopy.size() < MAX_NETHER_CANOPY; dz++) {
				for (int y = topY - 16; y <= topY + 1 && canopy.size() < MAX_NETHER_CANOPY; y++) {
					BlockPos candidate = new BlockPos(footprint.centerX() + dx, y, footprint.centerZ() + dz);
					if (!level.isLoaded(candidate) || !isInsideNetherHat(candidate, footprint, topY, otherTrees)) continue;
					if (isNaturalNetherCanopy(level, candidate, logBlock)) canopy.add(candidate);
				}
			}
		}
		return canopy;
	}

	// Find nearby grounded fungus stems that can own a touching section of hat. Splitting hat
	// blocks by their nearest grounded stem prevents two same-color caps from being one BFS tree.
	private static Set<StemColumn> findOtherNetherStemColumns(
		final ServerLevel level, final BlockPos origin, final NetherStemFootprint footprint, final int topY
	) {
		Set<StemColumn> result = new HashSet<>();
		for (int x = footprint.centerX() - 8; x <= footprint.centerX() + 8; x++) {
			for (int z = footprint.centerZ() - 8; z <= footprint.centerZ() + 8; z++) {
				if (footprint.contains(new BlockPos(x, origin.getY(), z))) continue;
				for (int y = topY - 16; y <= topY + 1; y++) {
					BlockPos candidate = new BlockPos(x, y, z);
					if (!level.isLoaded(candidate)) continue;
					BlockState state = level.getBlockState(candidate);
					if (!state.is(BlockTags.LOGS) || PlayerPlacedBlocks.isPlaced(level, candidate)) continue;
					Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
					if (!id.getNamespace().equals("minecraft")) continue;
					String family = woodFamily(id.getPath());
					if ((family.equals("crimson") || family.equals("warped"))
						&& standsOnTheGround(level, candidate, origin, state.getBlock())) {
						result.add(new StemColumn(x, z));
						break;
					}
				}
			}
		}
		return result;
	}

	private static boolean isInsideNetherHat(
		final BlockPos pos, final NetherStemFootprint footprint, final int topY, final Set<StemColumn> otherTrees
	) {
		int radius = footprint.thick() ? 4 : 3;
		if (!(Math.abs(pos.getX() - footprint.centerX()) <= radius
			&& Math.abs(pos.getZ() - footprint.centerZ()) <= radius
			&& pos.getY() >= topY - 16 && pos.getY() <= topY + 1)) return false;
		int targetDistance = Integer.MAX_VALUE;
		int targetRadius = footprint.thick() ? 1 : 0;
		for (int dx = -targetRadius; dx <= targetRadius; dx++) {
			for (int dz = -targetRadius; dz <= targetRadius; dz++) {
				int xDistance = pos.getX() - footprint.centerX() - dx;
				int zDistance = pos.getZ() - footprint.centerZ() - dz;
				targetDistance = Math.min(targetDistance, xDistance * xDistance + zDistance * zDistance);
			}
		}
		for (StemColumn other : otherTrees) {
			int xDistance = pos.getX() - other.x();
			int zDistance = pos.getZ() - other.z();
			if (xDistance * xDistance + zDistance * zDistance <= targetDistance) return false;
		}
		return true;
	}

	private record StemColumn(int x, int z) {}

	private static boolean isNaturalNetherCanopy(final ServerLevel level, final BlockPos pos, final Block logBlock) {
		BlockState state = level.getBlockState(pos);
		Identifier id = BuiltInRegistries.BLOCK.getKey(logBlock);
		boolean matchingHat = woodFamily(id.getPath()).equals("crimson")
			? state.is(Blocks.NETHER_WART_BLOCK) || state.is(Blocks.SHROOMLIGHT)
			: state.is(Blocks.WARPED_WART_BLOCK) || state.is(Blocks.SHROOMLIGHT);
		return matchingHat && !PlayerPlacedBlocks.isPlaced(level, pos);
	}

	private static void removeNetherCanopy(final ServerLevel level, final ItemStack axe, final Set<BlockPos> canopy) {
		int fortuneLevel = fortuneLevel(level, axe);
		float fungusDropChance = NETHER_FUNGUS_DROP_CHANCES[Math.min(fortuneLevel, NETHER_FUNGUS_DROP_CHANCES.length - 1)];
		for (BlockPos canopyPos : canopy) {
			Block block = level.getBlockState(canopyPos).getBlock();
			level.removeBlock(canopyPos, false);
			if (block == Blocks.SHROOMLIGHT) {
				Block.popResource(level, canopyPos, new ItemStack(Items.SHROOMLIGHT));
			} else if (RANDOM.nextFloat() < fungusDropChance) {
				ItemStack fungus = new ItemStack(block == Blocks.NETHER_WART_BLOCK ? Items.CRIMSON_FUNGUS : Items.WARPED_FUNGUS);
				Block.popResource(level, canopyPos, fungus);
			}
		}
	}

	private static int fortuneLevel(ServerLevel level, ItemStack stack) {
		Holder<Enchantment> fortune = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE);
		return EnchantmentHelper.getItemEnchantmentLevel(fortune, stack);
	}

	// Breaks a block like ServerLevel.destroyBlock does (drops, block removal, game event) but only
	// plays the break sound and particles when `effects` is set - see MAX_LOG_EFFECTS.
	private static void destroyBlock(final ServerLevel level, final BlockPos pos, final boolean drop, final Player player, final boolean effects) {
		if (effects) {
			level.destroyBlock(pos, drop, player, 512);
			return;
		}
		BlockState state = level.getBlockState(pos);
		if (state.isAir()) {
			return;
		}
		if (drop) {
			Block.dropResources(state, level, pos, state.hasBlockEntity() ? level.getBlockEntity(pos) : null, player, ItemStack.EMPTY);
		}
		if (level.setBlock(pos, level.getFluidState(pos).createLegacyBlock(), Block.UPDATE_ALL, 512)) {
			level.gameEvent(GameEvent.BLOCK_DESTROY, pos, GameEvent.Context.of(player, state));
		}
	}

	// Distance between the blocks that keep their sound: 1 (every block) while the count is at or
	// under the cap, then spread evenly.
	private static int effectStep(final int blocks, final int maxEffects) {
		return Math.max(1, (blocks + maxEffects - 1) / maxEffects);
	}

	// Puts the felled tree's own sapling (fungus, propagule) back where its trunk stood, taken from
	// the player's inventory: nothing is planted for a player who carries none. It only happens once
	// the whole trunk is gone: the ground under the cut must still accept the sapling, which a
	// remaining stump (or a cut made partway up) never does. Dark oak and pale oak only grow from a
	// 2x2 of saplings, and spruce/jungle grow their mega form from one, so those follow the
	// footprint of the 2x2 trunk that was just removed (a spruce or jungle falls back to a single
	// sapling when the player carries fewer than four); every other tree gets a single sapling.
	// Either all the saplings of a tree go down or none do.
	private static void replant(final ServerLevel level, final Player player, final Block logBlock, final BlockPos origin, final Set<BlockPos> logs) {
		Identifier logId = BuiltInRegistries.BLOCK.getKey(logBlock);
		if (!logId.getNamespace().equals("minecraft")) return;
		String family = woodFamily(logId.getPath());
		Block sapling = saplingFor(family);
		if (sapling == null) return;

		List<BlockPos> square = trunkSquare(level, origin, logs);
		boolean needsFour = family.equals("dark_oak") || family.equals("pale_oak");
		boolean mayBeMega = family.equals("spruce") || family.equals("jungle");
		List<BlockPos> targets;
		List<BlockPos> fallback = null;
		if (square != null && (needsFour || mayBeMega)) {
			targets = square;
			if (mayBeMega) {
				fallback = List.of(origin);
			}
		} else if (needsFour) {
			return;
		} else {
			targets = List.of(origin);
		}

		// Not planted right away: the swing that just felled the tree is usually still going, and
		// a sapling pops instantly, so the very next hit would knock it out again. It is planted a
		// moment later instead, once the chopping is over - and only then taken from the inventory.
		PENDING_SAPLINGS.add(new PendingSapling(
			level, player.getUUID(), sapling, targets, fallback, tickCounter + SAPLING_DELAY_TICKS
		));
	}

	private static int countItem(final Player player, final Item item) {
		int count = 0;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.is(item)) {
				count += stack.getCount();
			}
		}
		return count;
	}

	private static void takeItem(final Player player, final Item item, final int amount) {
		int remaining = amount;
		for (int slot = 0; slot < player.getInventory().getContainerSize() && remaining > 0; slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.is(item)) {
				int taken = Math.min(stack.getCount(), remaining);
				stack.shrink(taken);
				remaining -= taken;
			}
		}
		player.getInventory().setChanged();
	}

	private static boolean canPlant(final ServerLevel level, final List<BlockPos> targets, final BlockState saplingState) {
		for (BlockPos target : targets) {
			BlockState current = level.getBlockState(target);
			if (!level.isLoaded(target) || !(current.isAir() || current.canBeReplaced()) || !saplingState.canSurvive(level, target)) {
				return false;
			}
		}
		return true;
	}

	// Plants the saplings that have waited out their delay. The spot is checked again first: the
	// player may have built or planted something there in the meantime, which then wins.
	private static void tickSaplings() {
		tickCounter++;
		for (Iterator<PendingSapling> iterator = PENDING_SAPLINGS.iterator(); iterator.hasNext();) {
			PendingSapling pending = iterator.next();
			if (tickCounter < pending.dueTick()) {
				continue;
			}
			iterator.remove();
			plant(pending);
		}
	}

	// Plants the sapling(s) of one felled tree, if the player still carries enough of them and is
	// still in the same level. Creative players keep their items, like placing blocks by hand.
	private static void plant(final PendingSapling pending) {
		ServerLevel level = pending.level();
		Player player = level.getServer().getPlayerList().getPlayer(pending.playerId());
		if (player == null || player.level() != level) {
			return;
		}

		Item item = pending.sapling().asItem();
		BlockState state = pending.sapling().defaultBlockState();
		int carried = countItem(player, item);
		List<BlockPos> chosen = null;
		if (carried >= pending.targets().size() && canPlant(level, pending.targets(), state)) {
			chosen = pending.targets();
		} else if (pending.fallback() != null && carried >= pending.fallback().size() && canPlant(level, pending.fallback(), state)) {
			chosen = pending.fallback();
		}
		if (chosen == null) {
			return;
		}

		if (!player.isCreative()) {
			takeItem(player, item, chosen.size());
		}
		for (BlockPos target : chosen) {
			level.setBlock(target, state, Block.UPDATE_ALL);
		}
	}

	private record PendingSapling(
		ServerLevel level, UUID playerId, Block sapling, List<BlockPos> targets, @Nullable List<BlockPos> fallback, long dueTick
	) {}

	private static Block saplingFor(final String family) {
		return switch (family) {
			case "oak" -> Blocks.OAK_SAPLING;
			case "spruce" -> Blocks.SPRUCE_SAPLING;
			case "birch" -> Blocks.BIRCH_SAPLING;
			case "jungle" -> Blocks.JUNGLE_SAPLING;
			case "acacia" -> Blocks.ACACIA_SAPLING;
			case "dark_oak" -> Blocks.DARK_OAK_SAPLING;
			case "pale_oak" -> Blocks.PALE_OAK_SAPLING;
			case "cherry" -> Blocks.CHERRY_SAPLING;
			case "poplar" -> Blocks.POPLAR_SAPLING;
			case "mangrove" -> Blocks.MANGROVE_PROPAGULE;
			case "crimson" -> Blocks.CRIMSON_FUNGUS;
			case "warped" -> Blocks.WARPED_FUNGUS;
			default -> null;
		};
	}

	// The 2x2 footprint of a thick trunk just felled, as the four ground columns, or null for a
	// normal one-wide trunk. The felled trunk continues straight up from all four columns (the
	// layer above the cut is part of `logs`), and the other three base logs were already broken
	// to get here, so they are free again.
	private static List<BlockPos> trunkSquare(final ServerLevel level, final BlockPos origin, final Set<BlockPos> logs) {
		for (int dx = -1; dx <= 0; dx++) {
			for (int dz = -1; dz <= 0; dz++) {
				List<BlockPos> square = List.of(
					origin.offset(dx, 0, dz), origin.offset(dx + 1, 0, dz), origin.offset(dx, 0, dz + 1), origin.offset(dx + 1, 0, dz + 1)
				);
				boolean thick = true;
				for (BlockPos column : square) {
					if (!logs.contains(column.above()) || !(column.equals(origin) || level.getBlockState(column).isAir())) {
						thick = false;
						break;
					}
				}
				if (thick) return square;
			}
		}
		return null;
	}
}
