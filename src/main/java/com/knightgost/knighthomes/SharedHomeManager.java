package com.knightgost.knighthomes;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.HashSet;
import java.util.Set;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public class SharedHomeManager {

    private static final int MAX_SHARED_HOMES = 5;

    private final File file;
    private final JavaPlugin plugin;
    private YamlConfiguration data;

    public record SharedHome(UUID ownerUUID, int homeSlot) {
    }

    public SharedHomeManager(JavaPlugin plugin) {
        this.plugin = plugin;

        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }

        this.file = new File(plugin.getDataFolder(), "shared-homes.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    // Count unique homes shared by an owner
    public int getOwnedSharedHomeCount(UUID ownerUUID) {

        Set<Integer> sharedSlots = new HashSet<>();

        ConfigurationSection shares = data.getConfigurationSection("shares");

        if (shares == null) {
            return 0;
        }

        for (String recipientKey : shares.getKeys(false)) {

            String path = "shares." + recipientKey + "." + ownerUUID;
            ConfigurationSection homes = data.getConfigurationSection(path);

            if (homes == null) {
                continue;
            }

            for (String slotKey : homes.getKeys(false)) {
                try {
                    sharedSlots.add(Integer.parseInt(slotKey));
                } catch (NumberFormatException ignored) {
                }
            }
        }

        return sharedSlots.size();
    }

    // Share a home with another player
    public boolean addShare(UUID ownerUUID, int homeSlot, UUID recipientUUID) {

        if (ownerUUID.equals(recipientUUID)) {
            return false;
        }

        if (homeSlot < 0 || homeSlot > 4) {
            return false;
        }

        String path = "shares." + recipientUUID + "." + ownerUUID + "." + homeSlot;

        // Prevent duplicate sharing
        if (data.contains(path)) {
            return false;
        }

        // Enforce the recipient's shared-home limit
        if (getSharedHomes(recipientUUID).size() >= MAX_SHARED_HOMES) {
            return false;
        }

        data.set(path, true);
        saveData();

        return true;
    }

    // Remove access to a shared home
    public boolean removeShare(UUID ownerUUID, int homeSlot, UUID recipientUUID) {

        String path = "shares." + recipientUUID + "." + ownerUUID + "." + homeSlot;

        if (!data.contains(path)) {
            return false;
        }

        data.set(path, null);
        saveData();

        return true;
    }

    // Get all homes shared with a player
    public List<SharedHome> getSharedHomes(UUID recipientUUID) {

        List<SharedHome> sharedHomes = new ArrayList<>();

        String path = "shares." + recipientUUID;
        ConfigurationSection owners = data.getConfigurationSection(path);

        if (owners == null) {
            return sharedHomes;
        }

        for (String ownerKey : owners.getKeys(false)) {

            UUID ownerUUID;

            try {
                ownerUUID = UUID.fromString(ownerKey);
            } catch (IllegalArgumentException e) {
                continue;
            }

            ConfigurationSection homes = owners.getConfigurationSection(ownerKey);

            if (homes == null) {
                continue;
            }

            for (String slotKey : homes.getKeys(false)) {

                try {
                    int slot = Integer.parseInt(slotKey);

                    if (slot >= 0 && slot <= 4) {
                        sharedHomes.add(new SharedHome(ownerUUID, slot));
                    }

                } catch (NumberFormatException ignored) {
                    // Ignore invalid home slots
                }
            }
        }

        return sharedHomes;
    }

    // Count shared homes received by a player
    public int getSharedHomeCount(UUID recipientUUID) {
        return getSharedHomes(recipientUUID).size();
    }

    // Remove every share associated with a deleted home
    public void removeSharesForHome(UUID ownerUUID, int homeSlot) {

        ConfigurationSection shares = data.getConfigurationSection("shares");

        if (shares == null) {
            return;
        }

        boolean changed = false;

        for (String recipientKey : shares.getKeys(false)) {

            String path = "shares." + recipientKey + "." + ownerUUID + "." + homeSlot;

            if (data.contains(path)) {
                data.set(path, null);
                changed = true;
            }
        }

        if (changed) {
            saveData();
        }
    }

    private void saveData() {
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save shared homes: " + e.getMessage());
        }
    }
}
