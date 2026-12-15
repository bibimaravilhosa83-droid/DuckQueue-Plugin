package me.duckmc.queue;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.Plugin;
import org.slf4j.Logger;

@Plugin(
    id = "duckqueue",
    name = "DuckQueue",
    version = "1.0.0",
    description = "Sistema global de filas da DuckMC"
)
public class DuckQueue {

    @Inject
    public DuckQueue(Logger logger) {
        logger.info("DuckQueue iniciado!");
    }

    @Subscribe
    public void onProxyInitialization(ProxyInitializeEvent event) {
        // inicialização do sistema de filas
    }
}
