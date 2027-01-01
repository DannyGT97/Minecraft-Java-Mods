package io.github.dannygt97.holoprint.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.isxander.controlify.api.ControlifyApi;
import dev.isxander.controlify.api.InputMode;
import dev.isxander.controlify.api.action.Action;
import dev.isxander.controlify.api.action.ActionAccessor;
import dev.isxander.controlify.api.action.ActionBinding;
import dev.isxander.controlify.api.action.ActionLayerMode;
import dev.isxander.controlify.api.action.ActionLayerRegistry;
import dev.isxander.controlify.api.action.ActionProxyManager;
import dev.isxander.controlify.api.action.ActionSpec;
import dev.isxander.controlify.api.action.ActionSpecRegistry;
import dev.isxander.controlify.api.action.BuiltinActionLayers;
import dev.isxander.controlify.api.controller.Controller;
import dev.isxander.controlify.api.gui.font.ActionGlyphs;
import dev.isxander.controlify.api.input.LogicalInput;
import dev.isxander.controlify.api.utils.event.EventSource;
import dev.isxander.controlify.impl.controller.input.InputComponentImpl;
import dev.isxander.controlify.impl.input.signal.PhysicalInputSignal;
import io.github.dannygt97.holoprint.freecam.Freecam;
import io.github.dannygt97.holoprint.placement.EditorKeys;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Everything that talks to Controlify. Every action of the editor is a key mapping already; here each one also becomes a Controlify
 * action that presses that key mapping when its button is pressed, so the controller and the keyboard share the code that does the
 * work. Controlify lists them under "Holoprint" in its controls (and so in its radial menu, where every binding can be put). Called only when Controlify is installed.
 */
final class ControlifyBridge {
	private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("holoprint");
	private static final Map<KeyMapping, ActionAccessor> ACTIONS = new HashMap<>();
	/** On only while the free camera flies, over the game's own actions: a button used here is the editor's then and the game's the rest of the time. */
	private static final Identifier EDITOR_LAYER = Identifier.fromNamespaceAndPath("holoprint", "editor");

	private ControlifyBridge() {}

	/** True while a controller is connected and Controlify's input mode is not keyboard and mouse. */
	static boolean active() {
		try {
			ControlifyApi api = ControlifyApi.get();
			return api.getCurrentController().isPresent() && !api.currentInputMode().isKeyboardMouse();
		} catch (Throwable e) {
			return false;
		}
	}

	/** True while the controller is the input being used (not the mixed mode, where the keyboard works as well). */
	static boolean exclusive() {
		try {
			ControlifyApi api = ControlifyApi.get();
			return api.getCurrentController().isPresent() && api.currentInputMode() == InputMode.CONTROLLER;
		} catch (Throwable e) {
			return false;
		}
	}

	/** True while a controller is connected, whichever input the player is using. */
	static boolean connected() {
		try {
			return ControlifyApi.get().getCurrentController().isPresent();
		} catch (Throwable e) {
			return false;
		}
	}

	private static Controller controller() {
		return ControlifyApi.get().getCurrentController().orElse(null);
	}

	private static Action action(KeyMapping key) {
		ActionAccessor accessor = ACTIONS.get(key);
		Controller controller = controller();
		return accessor == null || controller == null ? null : accessor.onOrNull(controller);
	}

	/** True when the controller button of {@code key} is the one Holoprint gives it by default. */
	static boolean isDefault(KeyMapping key) {
		try {
			Action action = action(key);
			return action == null || action.bindings().equals(action.defaultBindings());
		} catch (Throwable e) {
			return true;
		}
	}

	static void reset(KeyMapping key) {
		try {
			Action action = action(key);
			if (action != null) {
				action.setBindings(action.defaultBindings());
			}
		} catch (Throwable e) {
			LOGGER.warn("Holoprint could not reset a controller binding", e);
		}
	}

	/** The first input that went down on the controller since a button is being waited for, and the subscription that watches for it. */
	private static volatile Identifier pressed;
	private static EventSource.Subscription watching;

	private static void stopWatching() {
		if (watching != null) {
			watching.close();
			watching = null;
		}
	}

	/**
	 * Starts watching the controller for a button. Controlify's API only tells about actions, not buttons, so this is the one place that reads its
	 * internals: if they change, waiting for a button stops working here and the button has to be set in Controlify's own controls.
	 */
	static void beginCapture() {
		try {
			stopWatching();
			pressed = null;
			Controller controller = controller();
			if (controller == null) {
				return;
			}
			watching = ((InputComponentImpl) controller.input()).inputPipeline().sourceProcessedPhysicalSignals().subscribe(signal -> {
				if (pressed != null) {
					return;
				}
				if (signal instanceof PhysicalInputSignal.ButtonChanged button && button.state()) {
					pressed = button.input();
				} else if (signal instanceof PhysicalInputSignal.AxisMoved axis && axis.value() > 0.8F) {
					pressed = axis.input();
				}
			});
		} catch (Throwable e) {
			LOGGER.warn("Holoprint could not read the controller", e);
		}
	}

	/** Gives {@code key} the first button that goes down on the controller (not one that was already down); true when it did. */
	static boolean capture(KeyMapping key) {
		try {
			Identifier input = pressed;
			Action action = input == null ? null : action(key);
			if (action == null) {
				return false;
			}
			stopWatching();
			pressed = null;
			action.setBindings(List.of(ActionBinding.of(new LogicalInput.Single(input))));
			return true;
		} catch (Throwable e) {
			LOGGER.warn("Holoprint could not read the controller", e);
			return false;
		}
	}

	static Component glyph(KeyMapping key) {
		try {
			Action action = action(key);
			return action == null || action.bindings().isEmpty() ? null : ActionGlyphs.action(ACTIONS.get(key));
		} catch (Throwable e) {
			return null;
		}
	}

	/** The glyph of one of Controlify's own actions (the ones of the game itself), or null when it has no button. */
	static Component gameGlyph(String name) {
		try {
			Controller controller = controller();
			if (controller == null) {
				return null;
			}
			// What sneaking does in the editor (going down) has an action of its own.
			Identifier id = name.equals("sneak") ? Identifier.fromNamespaceAndPath("holoprint", "fly_down") : Identifier.fromNamespaceAndPath("controlify", name);
			Action action = controller.input().getAction(id);
			return action == null || action.bindings().isEmpty() ? null : ActionGlyphs.action(id);
		} catch (Throwable e) {
			return null;
		}
	}

	/** Lowers the free camera while its button is held. Controlify's own sneaking goes on with one press and off with another, in flight too. */
	private static ActionAccessor flyDown;

	static boolean flyingDown() {
		try {
			Controller controller = controller();
			Action action = flyDown == null || controller == null ? null : flyDown.onOrNull(controller);
			return action != null && action.latch().isLatchActive();
		} catch (Throwable e) {
			return false;
		}
	}

	static void registerLayer(ActionLayerRegistry layers) {
		layers.layer(EDITOR_LAYER).mode(ActionLayerMode.OVERLAY).activeWhen(mc -> Freecam.isActive()).requires(BuiltinActionLayers.IN_GAME).above(BuiltinActionLayers.IN_GAME).below(BuiltinActionLayers.ANY_SCREEN).register();
	}

	/**
	 * The id every action is registered under is {@code holoprint:<key mapping name without its prefix>}. The default buttons are in
	 * {@code assets/controlify/controller/default_bind/default.json}: B has no job in the game itself, and the pick-block button (D-pad left) is
	 * taken over by the editor while the camera flies.
	 */
	static void registerActions(ActionSpecRegistry api) {
		Component category = Component.translatable("holoprint.controlify.category");
		flyDown = api.register(ActionSpec.builder()
			.id(Identifier.fromNamespaceAndPath("holoprint", "fly_down"))
			.category(category)
			.name(Component.translatable("holoprint.controlify.fly_down"))
			.description(Component.translatable("holoprint.controlify.desc.fly_down"))
			.layer(EDITOR_LAYER)
			.build());
		add(api, category, EditorKeys.PAD_BACK, "pad_back");
		add(api, category, EditorKeys.ROTATE, "rotate", EDITOR_LAYER);
		add(api, category, EditorKeys.EDITOR, "editor");
		add(api, category, EditorKeys.MODE, "mode");
		add(api, category, EditorKeys.INTERFACE, "interface");
		add(api, category, EditorKeys.CANCEL, "cancel");
		add(api, category, EditorKeys.MIRROR, "mirror");
		add(api, category, EditorKeys.FORWARD, "nudge_forward");
		add(api, category, EditorKeys.BACK, "nudge_back");
		add(api, category, EditorKeys.LEFT, "nudge_left");
		add(api, category, EditorKeys.RIGHT, "nudge_right");
		add(api, category, EditorKeys.UP, "nudge_up");
		add(api, category, EditorKeys.DOWN, "nudge_down");
		add(api, category, EditorKeys.SPEED_DOWN, "speed_down");
		add(api, category, EditorKeys.SPEED_UP, "speed_up");
		add(api, category, EditorKeys.COPY, "copy");
		add(api, category, EditorKeys.CUT, "cut");
		add(api, category, EditorKeys.PASTE, "paste");
		add(api, category, EditorKeys.DELETE, "delete");
		add(api, category, EditorKeys.SAVE, "save");
		add(api, category, EditorKeys.BUILD, "build");
		add(api, category, EditorKeys.MATERIALS, "materials");
		add(api, category, EditorKeys.PIN_MATERIALS, "pin_materials");
		add(api, category, EditorKeys.LAYER_UP, "layer_up");
		add(api, category, EditorKeys.LAYER_DOWN, "layer_down");
		add(api, category, EditorKeys.LAYER_MODE, "layer_mode");
		add(api, category, EditorKeys.EASY_PLACE, "easy_place");
		add(api, category, EditorKeys.AUTO_FILL, "auto_fill");
	}

	/** Every action holds its key mapping down while its button is held (Controlify then does not make an action of its own for the key). */
	static void registerProxies(ActionProxyManager proxies) {
		ACTIONS.forEach((key, action) -> proxies.proxyKeyMapping(action, key));
	}

	private static void add(ActionSpecRegistry api, Component category, KeyMapping key, String name) {
		add(api, category, key, name, BuiltinActionLayers.IN_GAME);
	}

	private static void add(ActionSpecRegistry api, Component category, KeyMapping key, String name, Identifier layer) {
		ACTIONS.put(key, api.register(ActionSpec.builder()
			.id(Identifier.fromNamespaceAndPath("holoprint", name))
			.category(category)
			.name(Component.translatable("key.holoprint." + name))
			.description(Component.translatable("holoprint.controlify.desc." + name))
			.layer(layer)
			.build()));
	}
}
