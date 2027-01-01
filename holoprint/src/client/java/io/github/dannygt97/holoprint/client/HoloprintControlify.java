package io.github.dannygt97.holoprint.client;

import dev.isxander.controlify.api.ControlifyEntrypoint;
import dev.isxander.controlify.api.action.ActionEvents;
import io.github.dannygt97.holoprint.placement.EditorKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Holoprint's entry point for Controlify (only called when Controlify is installed). It gives the editor's actions their controller
 * bindings; a failure here is logged and must never keep Controlify from starting.
 */
public final class HoloprintControlify implements ControlifyEntrypoint {
	private static final Logger LOGGER = LoggerFactory.getLogger("holoprint");

	@Override
	public void onControlifyInitialize() {
		ActionEvents.REGISTER_LAYERS.subscribeForever(layers -> guarded(() -> ControlifyBridge.registerLayer(layers)));
		ActionEvents.REGISTER_ACTIONS.subscribeForever(actions -> guarded(() -> {
			EditorKeys.init();
			ControlifyBridge.registerActions(actions);
		}));
		ActionEvents.REGISTER_PROXIES.subscribeForever(proxies -> guarded(() -> ControlifyBridge.registerProxies(proxies)));
	}

	private static void guarded(Runnable register) {
		try {
			register.run();
		} catch (Throwable e) {
			LOGGER.warn("Holoprint could not register its controller bindings", e);
		}
	}
}
