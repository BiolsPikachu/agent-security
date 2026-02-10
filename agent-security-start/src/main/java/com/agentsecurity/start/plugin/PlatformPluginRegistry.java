package com.agentsecurity.start.plugin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class PlatformPluginRegistry {

    private final Map<String, PlatformPlugin> plugins = new ConcurrentHashMap<>();

    public void register(PlatformPlugin plugin) {
        plugins.put(plugin.pluginId(), plugin);
    }

    public boolean unregister(String pluginId) {
        return plugins.remove(pluginId) != null;
    }

    public Optional<PlatformPlugin> find(String pluginId) {
        return Optional.ofNullable(plugins.get(pluginId));
    }

    public List<PluginDescriptor> listAll() {
        return plugins.values().stream()
                .sorted(Comparator.comparingInt(PlatformPlugin::order).thenComparing(PlatformPlugin::pluginId))
                .map(plugin -> new PluginDescriptor(
                        plugin.pluginId(),
                        plugin.displayName(),
                        plugin.pluginType(),
                        plugin.description(),
                        plugin.version(),
                        plugin.order()
                ))
                .toList();
    }

    public List<PluginDescriptor> listByType(PlatformPluginType type) {
        return listAll().stream().filter(item -> item.pluginType() == type).toList();
    }

    public List<PlatformAdapterPlugin> adapters() {
        List<PlatformAdapterPlugin> result = new ArrayList<>();
        for (PlatformPlugin plugin : plugins.values()) {
            if (plugin instanceof PlatformAdapterPlugin adapterPlugin) {
                result.add(adapterPlugin);
            }
        }
        result.sort(Comparator.comparingInt(PlatformAdapterPlugin::order));
        return result;
    }

    public Optional<ScannerPlugin> scanner(String pluginId) {
        PlatformPlugin plugin = plugins.get(pluginId);
        if (plugin instanceof ScannerPlugin scannerPlugin) {
            return Optional.of(scannerPlugin);
        }
        return Optional.empty();
    }

    public Optional<RemediationPlugin> remediation(String pluginId) {
        PlatformPlugin plugin = plugins.get(pluginId);
        if (plugin instanceof RemediationPlugin remediationPlugin) {
            return Optional.of(remediationPlugin);
        }
        return Optional.empty();
    }
}
