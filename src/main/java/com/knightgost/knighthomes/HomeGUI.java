package com.knightgost.knighthomes;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

public class HomeGUI implements Listener {
    public static Map<UUID, Integer> deletingHomeSlot = new HashMap<>();

    // Personal home
    public static final Map<UUID, BukkitTask> activeDeleteTasks = new ConcurrentHashMap<>();
    public static final Map<UUID, Integer> activeDeleteSlots = new ConcurrentHashMap<>();

    // Shared home
    private static final Map<UUID, BukkitTask> activeSharedDeleteTasks = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> activeSharedDeleteSlots = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> readySharedDeleteSlots = new ConcurrentHashMap<>();
    private static final Set<UUID> managingSharedHomes = new HashSet<>();
    private static final Map<UUID, Long> sharedModeToggleCooldowns = new ConcurrentHashMap<>();

    private final HomeManager homeManager;
    private final JavaPlugin plugin;

    public HomeGUI(JavaPlugin plugin) {
        this.plugin = plugin;
        this.homeManager = new HomeManager(plugin);
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public static int getMaxHomesAllowed(Player player) {
        for (int i = 5; i >= 1; i--) {
            if (player.hasPermission("knighthomes.home.limit." + i)) {
                return i;
            }
        }

        int defaultLimit = KnightHomes.getInstance()
                .getConfig()
                .getInt("default-home-limit", 1);

        return Math.max(1, Math.min(defaultLimit, 5));
    }

    public void openHomeGui(Player player) {
        managingSharedHomes.remove(player.getUniqueId());
        renderHomeGui(player);
    }

    private void renderHomeGui(Player player) {

        Inventory gui = Bukkit.createInventory(player, 54, Component.text("§6§lKnightHomes"));

        // ─── Player Head (slot 10) ───
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta headMeta = (SkullMeta) head.getItemMeta();
        headMeta.setOwningPlayer(player);
        headMeta.displayName(
                MessageUtils.getColoredIconMessage(plugin, "player", "&e" + player.getName()));

        int ownedHomes = 0;
        int maxHomes = getMaxHomesAllowed(player);
        int sharedHomeCount = KnightHomes.getInstance()
                .getSharedHomeManager()
                .getOwnedSharedHomeCount(player.getUniqueId());

        for (int i = 0; i < maxHomes; i++) {
            if (HomeManager.loadHome(player.getUniqueId(), i) != null)
                ownedHomes++;
        }

        headMeta.lore(List.of(
                MessageUtils.getColoredIconMessage(plugin, "homes_owned",
                        "§aʜᴏᴍᴇꜱ ᴏᴡɴᴇᴅ: §f" + ownedHomes + "/" + maxHomes),
                MessageUtils.getColoredIconMessage(plugin, "shared_homes",
                        "§bꜱʜᴀʀᴇᴅ ʜᴏᴍᴇꜱ: §f" + sharedHomeCount + "/" + ownedHomes)));

        head.setItemMeta(headMeta);
        gui.setItem(10, head);

        // ─── Personal Homes ───
        int[] homeSlots = { 12, 13, 14, 15, 16 };
        int deleteSlot = 21;

        // ─── Other Accessible Homes ───
        // int[] homeSlotsads = {20, 21, 22, 23, 24};

        for (int i = 0; i < 5; i++) {
            Location home = HomeManager.loadHome(player.getUniqueId(), i);

            boolean slotUnlocked = i < maxHomes;

            // Bed Item to represent home
            ItemStack bed = new ItemStack(
                    home != null ? Material.LIME_BED : slotUnlocked ? Material.GRAY_BED : Material.RED_BED);
            ItemMeta bedMeta = bed.getItemMeta();
            bedMeta.displayName(
                    home != null
                            ? MessageUtils.getColoredIconMessage(plugin, "home_slot", "§aʜᴏᴍᴇ " + (i + 1))
                            : slotUnlocked
                                    ? MessageUtils.getColoredIconMessage(plugin, "empty_slot",
                                            "§7ᴇᴍᴘᴛʏ ꜱʟᴏᴛ " + (i + 1))
                                    : MessageUtils.getColoredIconMessage(plugin, "locked_slot", "§cʟᴏᴄᴋᴇᴅ ꜱʟᴏᴛ"));
            bedMeta.lore(List.of(
                    Component.text(
                            home != null ? "§7Left-click to §ateleport"
                                    : slotUnlocked ? "§7No home set" : "§cMax homes reached."),
                    Component.text("§8Slot: §f#" + (i + 1))));
            bed.setItemMeta(bedMeta);
            gui.setItem(homeSlots[i], bed);

            // Dye Items or redstone for delete
            ItemStack dye = new ItemStack(
                    home != null ? Material.RED_DYE : slotUnlocked ? Material.GRAY_DYE : Material.REDSTONE);
            ItemMeta dyeMeta = dye.getItemMeta();
            dyeMeta.displayName(
                    home != null
                            ? MessageUtils.getColoredIconMessage(plugin, "delete_home", "§cᴅᴇʟᴇᴛᴇ ʜᴏᴍᴇ " + (i + 1))
                            : slotUnlocked
                                    ? MessageUtils.getColoredIconMessage(plugin, "set_home", "§7ꜱᴇᴛ ʜᴏᴍᴇ " + (i + 1))
                                    : MessageUtils.getColoredIconMessage(plugin, "locked_slot", "§cꜱʟᴏᴛ ʟᴏᴄᴋᴇᴅ"));
            dyeMeta.lore(List.of(
                    Component.text(
                            home != null ? "§7Right-click to §cdelete home"
                                    : slotUnlocked ? "§7Right-click to §aset home here"
                                            : "§cYou can’t set more homes.")));
            dye.setItemMeta(dyeMeta);
            gui.setItem(deleteSlot++, dye);
        }

        // ─── Manage Shared Homes Toggle ───
        ItemStack manageItem = new ItemStack(Material.SHEARS);
        ItemMeta manageMeta = manageItem.getItemMeta();

        manageMeta.displayName(
                MessageUtils.getColoredIconMessage(
                        plugin,
                        "manage_shared_homes",
                        "§eManage Shared Homes"));

        // ─── Manage Shared Homes Toggle ───
        boolean isManaging = managingSharedHomes.contains(player.getUniqueId());

        manageMeta.displayName(
                MessageUtils.getColoredIconMessage(
                        plugin,
                        "manage_shared_homes",
                        isManaging ? "§cDisable Delete Mode" : "§eManage Shared Homes"));

        manageMeta.lore(List.of(
                Component.text(isManaging
                        ? "§cENABLED"
                        : "§aDISABLED"),
                Component.text(""),
                Component.text(isManaging
                        ? "§7Right-click disable §cdelete home"
                        : "§7Right-click enable §cdelete mode")));

        manageItem.setItemMeta(manageMeta);
        gui.setItem(37, manageItem);

        // ─── Shared Homes ───
        SharedHomeManager sharedManager = KnightHomes.getInstance().getSharedHomeManager();

        List<SharedHomeManager.SharedHome> sharedHomes = sharedManager.getSharedHomes(player.getUniqueId());

        for (int i = 0; i < sharedHomes.size() && i < 5; i++) {

            SharedHomeManager.SharedHome sharedHome = sharedHomes.get(i);

            UUID ownerUUID = sharedHome.ownerUUID();
            int homeSlot = sharedHome.homeSlot();

            // Get the owner's player head
            ItemStack ownerHead = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta skullMeta = (SkullMeta) ownerHead.getItemMeta();

            skullMeta.setOwningPlayer(Bukkit.getOfflinePlayer(ownerUUID));

            String ownerName = Bukkit.getOfflinePlayer(ownerUUID).getName();

            if (ownerName == null) {
                ownerName = "Unknown Player";
            }

            skullMeta.displayName(
                    MessageUtils.getColoredIconMessage(plugin, "shared_home_name",
                            "§e" + ownerName + "'s Home"));

            boolean deleteMode = managingSharedHomes.contains(player.getUniqueId());

            skullMeta.lore(List.of(
                    Component.text("§7Home: §f" + (homeSlot + 1)),
                    Component.text(""),
                    Component.text(deleteMode
                            ? "§7Right-click to §cremove home"
                            : "§7Left-click to §ateleport"),
                    Component.text("§8Slot: §f#" + (i + 1))));

            ownerHead.setItemMeta(skullMeta);

            // Bottom row: slots 39–43
            gui.setItem(39 + i, ownerHead);
        }

        player.openInventory(gui);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        HumanEntity clicker = event.getWhoClicked();
        if (!(clicker instanceof Player player))
            return;

        String rawTitle = Component.text("§6§lKnightHomes").toString();
        if (!event.getView().title().toString().equals(rawTitle))
            return;

        event.setCancelled(true);

        int slot = event.getSlot();
        ClickType click = event.getClick();
        UUID uuid = player.getUniqueId();

        // ─── Toggle Shared Home Delete Mode ───

        if (slot == 37) {

            long now = System.currentTimeMillis();
            Long nextAllowed = sharedModeToggleCooldowns.get(uuid);

            if (nextAllowed != null && now < nextAllowed) {
                long remaining = (nextAllowed - now + 999) / 1000;
                player.sendMessage("§cWait " + remaining + "s before switching mode again.");
                return;
            }

            sharedModeToggleCooldowns.put(uuid, now + 3000);

            if (managingSharedHomes.contains(uuid)) {
                managingSharedHomes.remove(uuid);
                player.sendMessage("§aShared-home delete mode disabled.");
            } else {
                managingSharedHomes.add(uuid);
                player.sendMessage("§eShared-home delete mode enabled.");
            }

            renderHomeGui(player);
            return;
        }

        // ─── Shared Home Click ───
        if (slot >= 39 && slot <= 43) {

            int sharedIndex = slot - 39;

            SharedHomeManager manager = KnightHomes.getInstance().getSharedHomeManager();

            List<SharedHomeManager.SharedHome> sharedHomes = manager.getSharedHomes(uuid);

            if (sharedIndex >= sharedHomes.size()) {
                return;
            }

            SharedHomeManager.SharedHome sharedHome = sharedHomes.get(sharedIndex);

            UUID ownerUUID = sharedHome.ownerUUID();
            int homeSlot = sharedHome.homeSlot();

            // -----------------------

            // // Load the owner's actual home location
            // Location home = HomeManager.loadHome(ownerUUID, homeSlot);

            // // Handle deleted or unavailable homes
            // if (home == null) {
            // manager.removeShare(ownerUUID, homeSlot, uuid);
            // player.sendMessage("§cThis shared home is no longer available.");
            // player.closeInventory();
            // return;
            // }
            // ─── Delete Mode ───
            if (managingSharedHomes.contains(uuid)) {

                // Confirm deletion if countdown has finished
                if (readySharedDeleteSlots.getOrDefault(uuid, -1) == slot) {

                    boolean removed = manager.removeShare(
                            ownerUUID,
                            homeSlot,
                            uuid);

                    readySharedDeleteSlots.remove(uuid);
                    activeSharedDeleteSlots.remove(uuid);

                    if (removed) {
                        player.sendMessage("§aShared-home access successfully removed.");
                        player.playSound(
                                player.getLocation(),
                                Sound.ENTITY_ITEM_BREAK,
                                1f,
                                1f);
                    } else {
                        player.sendMessage("§cThis shared-home permission no longer exists.");
                    }

                    player.closeInventory();
                    return;
                }

                // Cancel any previous deletion countdown
                BukkitTask personalTask = activeDeleteTasks.remove(uuid);

                if (personalTask != null) {
                    personalTask.cancel();
                }

                activeDeleteSlots.remove(uuid);

                cancelSharedDeleteCountdown(uuid);

                activeSharedDeleteSlots.put(uuid, slot);

                renderHomeGui(player);

                // player.sendMessage("§eConfirm shared-home removal in 5 seconds.");

                final Inventory topInv = player.getOpenInventory().getTopInventory();
                final int selectedSlot = slot;
                final int selectedHome = homeSlot;

                BukkitTask task = new BukkitRunnable() {

                    int secondsLeft = 5;

                    @Override
                    public void run() {

                        if (!player.isOnline()
                                || !player.getOpenInventory().getTopInventory().equals(topInv)
                                || !managingSharedHomes.contains(uuid)
                                || !activeSharedDeleteSlots.containsKey(uuid)
                                || activeSharedDeleteSlots.get(uuid) != selectedSlot) {

                            activeSharedDeleteTasks.remove(uuid);
                            activeSharedDeleteSlots.remove(uuid);
                            readySharedDeleteSlots.remove(uuid);
                            cancel();
                            return;
                        }

                        ItemStack item = topInv.getItem(selectedSlot);

                        if (item == null || !item.hasItemMeta()) {
                            activeSharedDeleteTasks.remove(uuid);
                            activeSharedDeleteSlots.remove(uuid);
                            cancel();
                            return;
                        }

                        ItemMeta meta = item.getItemMeta();

                        if (secondsLeft == 0) {

                            meta.lore(List.of(
                                    Component.text("§7Home: §f" + (selectedHome + 1)),
                                    Component.text(""),
                                    Component.text("§7Click again to §c§lCONFIRM"),
                                    Component.text("§8Slot: §f#" + (selectedSlot - 38))));

                            item.setItemMeta(meta);
                            topInv.setItem(selectedSlot, item);

                            readySharedDeleteSlots.put(uuid, selectedSlot);
                            activeSharedDeleteTasks.remove(uuid);

                            cancel();
                            return;
                        }

                        meta.lore(List.of(
                                Component.text("§7Home: §f" + (selectedHome + 1)),
                                Component.text(""),
                                Component.text("§7Confirming in §f" + secondsLeft + "s"),
                                Component.text("§8Slot: §f#" + (selectedSlot - 38))));

                        item.setItemMeta(meta);
                        topInv.setItem(selectedSlot, item);

                        secondsLeft--;

                        player.playSound(
                                player.getLocation(),
                                Sound.BLOCK_STONE_PRESSURE_PLATE_CLICK_ON,
                                1f,
                                1f);
                    }

                }.runTaskTimer(plugin, 0L, 20L);

                activeSharedDeleteTasks.put(uuid, task);
                return;
            }

            // ─── Normal Teleport Mode ───
            Location home = HomeManager.loadHome(ownerUUID, homeSlot);

            if (home == null) {
                manager.removeShare(ownerUUID, homeSlot, uuid);
                player.sendMessage("§cThis shared home is no longer available.");
                openHomeGui(player);
                return;
            }

            if (click.isLeftClick()) {

                player.closeInventory();

                // Apply the existing combat restriction
                boolean combatBlockEnabled = plugin.getConfig().getBoolean("combat-teleport-block");

                boolean inCombat = CombatManager.isInCombat(player.getUniqueId());

                if (combatBlockEnabled && inCombat) {
                    player.sendMessage(
                            MessageUtils.getColoredIconMessage(
                                    plugin,
                                    "combat_teleport_blocked",
                                    "§cYou cannot teleport while in combat!"));

                    player.playSound(
                            player.getLocation(),
                            Sound.ENTITY_ENDERMAN_HURT,
                            1f,
                            1f);
                    return;
                }

                String ownerName = Bukkit.getOfflinePlayer(ownerUUID).getName();

                if (ownerName == null) {
                    ownerName = "Unknown Player";
                }
                String teleportString = "§aTeleported to " + ownerName
                        + "'s Home " + (homeSlot + 1) + ".";

                String message = LegacyComponentSerializer.legacySection().serialize(
                        MessageUtils.getColoredIconMessage(
                                plugin,
                                "home_teleport_success",
                                teleportString));

                TeleportUtils.teleportWithCountdown(
                        player,
                        home,
                        message,
                        plugin);
            }

            return;
        }

        // Personal home slots (12–16)
        if (slot >= 12 && slot <= 16) {
            int homeSlot = slot - 12;
            Location home = HomeManager.loadHome(uuid, homeSlot);

            if (click.isLeftClick() && home != null) {
                player.closeInventory();
                boolean combatBlockEnabled = plugin.getConfig().getBoolean("combat-teleport-block");
                boolean inCombat = CombatManager.isInCombat(player.getUniqueId());

                // Only block teleport and show message if combat-teleport-block is true
                if (combatBlockEnabled && inCombat) {
                    player.sendMessage(
                            MessageUtils.getColoredIconMessage(plugin, "combat_teleport_blocked",
                                    "§cYou cannot teleport while in combat!"));
                    player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_HURT, 1f, 1f);
                    return;
                }

                // If combat-teleport-block is false, just teleport normally even if in combat
                Component component = MessageUtils.getColoredIconMessage(plugin, "home_teleport_success",
                        "§aTeleported to your Home " + (homeSlot + 1) + ".");
                String message = LegacyComponentSerializer.legacySection().serialize(component);
                TeleportUtils.teleportWithCountdown(player, home, message, plugin);
            }

        }

        if (slot >= 21 && slot <= 25 && click.isRightClick()) {
            ItemStack clicked = event.getCurrentItem();
            if (clicked != null && clicked.hasItemMeta()) {
                ItemMeta meta = clicked.getItemMeta();
                if (meta != null && meta.hasLore()) {
                    List<Component> lore = meta.lore();
                    if (lore != null && !lore.isEmpty() &&
                            lore.get(0).equals(Component.text("§7Click again to §6§lCONFIRM"))) {

                        // Confirm delete
                        int homeSlot = slot - 21;
                        HomeManager.deleteHome(uuid, homeSlot);

                        // Remove all sharing permissions for this home
                        KnightHomes.getInstance()
                                .getSharedHomeManager()
                                .removeSharesForHome(uuid, homeSlot);

                        player.sendMessage(
                                MessageUtils.getColoredIconMessage(plugin, "home_deleted",
                                        "§cDeleted Home " + (homeSlot + 1) + "."));
                        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 1f);
                        player.closeInventory();

                        activeDeleteTasks.remove(uuid);
                        activeDeleteSlots.remove(uuid);
                        return;
                    }
                }
            }
        }

        // Handle delete (red dye) or set (gray dye)
        if (slot >= 21 && slot <= 25 && click.isRightClick()) {
            final int homeSlot = slot - 21;
            Location home = HomeManager.loadHome(uuid, homeSlot);

            if (home != null) {

                Integer previousSharedSlot = activeSharedDeleteSlots.get(uuid);

                if (previousSharedSlot != null) {
                    ItemStack previousItem = event.getInventory().getItem(previousSharedSlot);

                    if (previousItem != null && previousItem.hasItemMeta()) {
                        ItemMeta previousMeta = previousItem.getItemMeta();

                        previousMeta.lore(List.of(
                                Component.text("§7Home: §f"),
                                Component.text(""),
                                Component.text("§7Right-click to §cremove home"),
                                Component.text("§8Slot: §f#" + (previousSharedSlot - 38))));

                        previousItem.setItemMeta(previousMeta);
                    }
                }

                cancelSharedDeleteCountdown(uuid);

                // Cancel any previous delete countdown
                // Cancel any previous delete countdown
                if (activeDeleteTasks.containsKey(uuid)) {
                    activeDeleteTasks.get(uuid).cancel();

                    // Reset previous button (if same inventory still open)
                    Integer prevSlot = activeDeleteSlots.get(uuid);
                    if (prevSlot != null && player.getOpenInventory().getTopInventory().equals(event.getInventory())) {
                        Location prevHome = HomeManager.loadHome(uuid, prevSlot - 21);
                        if (prevHome != null) {
                            ItemStack resetDye = new ItemStack(Material.RED_DYE);
                            ItemMeta resetMeta = resetDye.getItemMeta();
                            resetMeta.displayName(MessageUtils.getColoredIconMessage(plugin, "delete_home",
                                    "§cᴅᴇʟᴇᴛᴇ ʜᴏᴍᴇ " + (prevSlot - 28)));
                            resetMeta.lore(List.of(Component.text("§7Right-click to §cdelete home")));
                            resetDye.setItemMeta(resetMeta);
                            event.getInventory().setItem(prevSlot, resetDye);
                        }
                    }
                }

                // Start new countdown
                BukkitTask task = new BukkitRunnable() {
                    int secondsLeft = 5;

                    @Override
                    public void run() {
                        if (!player.isOnline()
                                || !player.getOpenInventory().getTopInventory().equals(event.getInventory())) {
                            cancel();
                            return;
                        }

                        Inventory topInv = player.getOpenInventory().getTopInventory();

                        ItemStack dye = new ItemStack(Material.RED_DYE);
                        ItemMeta meta = dye.getItemMeta();

                        if (secondsLeft == 0) {
                            meta.displayName(MessageUtils.getColoredIconMessage(plugin, "delete_home",
                                    "§cᴅᴇʟᴇᴛᴇ ʜᴏᴍᴇ " + (homeSlot + 1)));
                            meta.lore(List.of(Component.text("§7Click again to §6§lCONFIRM")));
                            dye.setItemMeta(meta);
                            topInv.setItem(slot, dye);
                            cancel();
                            return;
                        }

                        meta.displayName(MessageUtils.getColoredIconMessage(plugin, "delete_home",
                                "§cᴅᴇʟᴇᴛᴇ ʜᴏᴍᴇ " + (homeSlot + 1)));
                        meta.lore(List.of(Component.text("§7Confirming in §f" + secondsLeft + "s")));
                        dye.setItemMeta(meta);
                        topInv.setItem(slot, dye);
                        secondsLeft--;
                        player.playSound(player.getLocation(), Sound.BLOCK_STONE_PRESSURE_PLATE_CLICK_ON, 1.0f, 1.0f);
                    }
                }.runTaskTimer(JavaPlugin.getProvidingPlugin(getClass()), 0L, 20L);

                activeDeleteTasks.put(uuid, task);
                activeDeleteSlots.put(uuid, slot);
                return;
            } else {
                ItemStack clickedItem = event.getCurrentItem();
                if (clickedItem == null || clickedItem.getType() != Material.GRAY_DYE) {
                    player.sendMessage("§cYou can’t set a home in a locked slot.");
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
                    return;
                }

                int maxHomes = HomeGUI.getMaxHomesAllowed(player);
                // homeSlot is 0-based (0–4), maxHomes is 1–5
                if (homeSlot >= maxHomes) {
                    player.sendMessage("§cYou have reached the maximum number of homes.");
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
                    return;
                }

                homeManager.saveHome(uuid, homeSlot, player.getLocation());
                player.sendMessage(
                        MessageUtils.getColoredIconMessage(plugin, "set_home_confirmed",
                                "§aSet Home at Slot " + (homeSlot + 1) + "."));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1f);
                player.closeInventory();
            }
        }
    }

    private void cancelSharedDeleteCountdown(UUID uuid) {
        BukkitTask task = activeSharedDeleteTasks.remove(uuid);

        if (task != null) {
            task.cancel();
        }

        activeSharedDeleteSlots.remove(uuid);
        readySharedDeleteSlots.remove(uuid);
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        HumanEntity human = event.getPlayer();
        if (!(human instanceof Player player))
            return;

        String rawTitle = Component.text("Homes (Max 5)").toString();
        if (!event.getView().title().toString().equals(rawTitle))
            return;

        HomeCommand.deletingHomeSlot.remove(player.getUniqueId());
    }

    public ItemStack buildHomeItem(int slot, UUID uuid) {
        Location home = HomeManager.loadHome(uuid, slot);
        if (home == null)
            return null;

        ItemStack item = new ItemStack(Material.GREEN_BED);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("§aHome " + (slot + 1)));
            meta.lore(List.of(
                    Component.text("§7Click to teleport"),
                    Component.text("§eRight-click to delete")));
            item.setItemMeta(meta);
        }
        return item;
    }
}
