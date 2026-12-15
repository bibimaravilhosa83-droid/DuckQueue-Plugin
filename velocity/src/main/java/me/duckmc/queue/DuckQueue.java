package me.duckmc.queue;

import com.google.inject.Inject;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.player.ServerConnectedEvent;
import com.velocitypowered.api.event.player.DisconnectEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.slf4j.Logger;

import java.util.*;
import java.util.concurrent.*;

@Plugin(
    id = "duckqueue",
    name = "DuckQueue",
    version = "1.0.0",
    description = "Sistema global de filas da DuckMC"
)
public class DuckQueue {

    private static final String ADMIN = "duckqueue.admin";
    private static final String VIP = "duckqueue.vip";
    private static final int MAX_QUEUE = 500;

    private final ProxyServer proxy;
    private final Logger logger;

    private final Queue<UUID> queue = new ConcurrentLinkedQueue<>();
    private final Set<UUID> queued = ConcurrentHashMap.newKeySet();

    private final MinecraftChannelIdentifier CHANNEL =
            MinecraftChannelIdentifier.from("duckqueue:control");

    private String mode = "CLOSED";

    private ScheduledExecutorService scheduler;

    @Inject
    public DuckQueue(ProxyServer proxy, Logger logger) {
        this.proxy = proxy;
        this.logger = logger;
    }

    @Subscribe
    public void onEnable(ProxyInitializeEvent event) {
        proxy.getChannelRegistrar().register(CHANNEL);

        proxy.getCommandManager().register(
                proxy.getCommandManager().metaBuilder("eventos").build(),
                new EventosCommand()
        );

        proxy.getCommandManager().register(
                proxy.getCommandManager().metaBuilder("fila").build(),
                new FilaCommand()
        );

        scheduler = Executors.newSingleThreadScheduledExecutor();

        scheduler.scheduleAtFixedRate(
                this::updateQueue,
                1,
                2,
                TimeUnit.SECONDS
        );

        logger.info("DuckQueue iniciado!");
    }

    private void join(Player player) {
        if (mode.equals("CLOSED")) {
            player.sendMessage(Component.text("§cA fila está fechada."));
            return;
        }

        if (mode.equals("VIP") && !player.hasPermission(VIP)
                && !player.hasPermission(ADMIN)) {
            player.sendMessage(Component.text("§cA fila é exclusiva para VIPs."));
            return;
        }

        if (mode.equals("ADMINS") && !player.hasPermission(ADMIN)) {
            player.sendMessage(Component.text("§cA fila é exclusiva para administradores."));
            return;
        }

        if (queued.contains(player.getUniqueId())) {
            player.sendMessage(Component.text("§eVocê já está na fila."));
            return;
        }

        if (queue.size() >= MAX_QUEUE) {
            player.sendMessage(Component.text("§cA fila está cheia."));
            return;
        }

        queue.add(player.getUniqueId());
        queued.add(player.getUniqueId());

        player.sendMessage(Component.text("§aVocê entrou na fila de Eventos!"));
        updateActionBars();
    }

    private void leave(Player player) {
        UUID id = player.getUniqueId();

        if (!queued.remove(id)) {
            player.sendMessage(Component.text("§cVocê não está na fila."));
            return;
        }

        queue.remove(id);
        player.sendMessage(Component.text("§eVocê saiu da fila."));
        updateActionBars();
    }

    private void updateQueue() {
        try {
            RegisteredServer target = proxy.getServer("Eventos").orElse(null);

            if (target == null) {
                return;
            }

            if (mode.equals("CLOSED") || queue.isEmpty()) {
                updateActionBars();
                return;
            }

            int online = target.getPlayersConnected().size();

            target.ping().whenComplete((ping, error) -> {
                if (error != null || ping == null) {
                    return;
                }

                int maximum = ping.getPlayers()
                        .map(players -> players.getMax())
                        .orElse(online);

                if (online < maximum) {
                    UUID next = queue.poll();

                    if (next == null) {
                        return;
                    }

                    queued.remove(next);

                    proxy.getPlayer(next).ifPresent(player ->
                            player.createConnectionRequest(target).connect()
                                    .whenComplete((result, connectError) -> {
                                        if (connectError != null
                                                || result == null
                                                || !result.isSuccessful()) {
                                            player.sendMessage(Component.text(
                                                    "§cNão foi possível entrar em Eventos."
                                            ));
                                        }
                                        updateActionBars();
                                    })
                    );
                }

                updateActionBars();
            });

        } catch (Exception exception) {
            logger.error("Erro ao atualizar fila", exception);
        }
    }

    private void updateActionBars() {
        int position = 0;

        for (UUID id : queue) {
            position++;

            final int currentPosition = position;

            proxy.getPlayer(id).ifPresent(player ->
                    player.sendActionBar(Component.text(
                            "§eFila: §bEventos §7#" + currentPosition
                    ))
            );
        }
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        UUID id = event.getPlayer().getUniqueId();

        if (queued.remove(id)) {
            queue.remove(id);
            updateActionBars();
        }
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!event.getIdentifier().equals(CHANNEL)) {
            return;
        }

        event.setResult(PluginMessageEvent.ForwardResult.handled());

        try {
            String message = new String(event.getData());

            if (message.contains("ALL")) {
                mode = "ALL";
            } else if (message.contains("VIP")) {
                mode = "VIP";
            } else if (message.contains("ADMINS")) {
                mode = "ADMINS";
            } else if (message.contains("CLOSED")) {
                mode = "CLOSED";
            }

            logger.info("Modo da fila alterado para: " + mode);

        } catch (Exception exception) {
            logger.error("Erro ao receber configuração da fila", exception);
        }
    }

    private class EventosCommand implements SimpleCommand {

        @Override
        public void execute(Invocation invocation) {
            if (!(invocation.source() instanceof Player player)) {
                return;
            }

            join(player);
        }
    }

    private class FilaCommand implements SimpleCommand {

        @Override
        public void execute(Invocation invocation) {
            if (!(invocation.source() instanceof Player player)) {
                return;
            }

            String[] args = invocation.arguments();

            if (args.length > 0 && args[0].equalsIgnoreCase("sair")) {
                leave(player);
                return;
            }

            if (args.length > 0 && args[0].equalsIgnoreCase("anunciar")) {
                if (!player.hasPermission(ADMIN)) {
                    player.sendMessage(Component.text("§cSem permissão."));
                    return;
                }

                String message = switch (mode) {
                    case "ALL" -> "§b[FILA] §aEVENTO ABERTO PARA TODOS! Use /eventos para entrar.";
                    case "VIP" -> "§b[FILA] §aEVENTO ABERTO PARA VIPs! Use /eventos para entrar.";
                    default -> null;
                };

                if (message != null) {
                    proxy.getAllPlayers().forEach(p ->
                            p.sendMessage(Component.text(message))
                    );
                }

                return;
            }

            if (queued.contains(player.getUniqueId())) {
                int position = 0;

                for (UUID id : queue) {
                    position++;
                    if (id.equals(player.getUniqueId())) {
                        break;
                    }
                }

                player.sendMessage(Component.text(
                        "§bSua posição na fila: §f#" + position
                ));
            } else {
                player.sendMessage(Component.text("§cVocê não está na fila."));
            }
        }
    }

    @Subscribe
    public void onShutdown(ProxyShutdownEvent event) {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }

        proxy.getChannelRegistrar().unregister(CHANNEL);
    }
                        }
