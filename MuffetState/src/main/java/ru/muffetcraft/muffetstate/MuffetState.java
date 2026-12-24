package ru.muffetcraft.muffetstate;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.Statistic;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class MuffetState extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private final MiniMessage mm = MiniMessage.miniMessage();

    private static final class StatsMenuHolder implements InventoryHolder {
        @Override
        public @NotNull Inventory getInventory() {
            return Bukkit.createInventory(this, 27);
        }
    }

    @Override
    public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);
        var cmd = getCommand("state");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
        getLogger().info("Плагин MuffetState успешно включён!");
    }

    private Component text(String miniMessage) {
        return mm.deserialize(miniMessage).decoration(TextDecoration.ITALIC, false);
    }

    private long getTotalBlocksBroken(Player player) {
        long total = 0;
        for (Material mat : Material.values()) {
            if (mat.isBlock() && !mat.isAir()) {
                try {
                    total += player.getStatistic(Statistic.MINE_BLOCK, mat);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return total;
    }

    private String formatPlaytime(Player player) {
        long ticks = player.getStatistic(Statistic.PLAY_ONE_MINUTE);
        long totalSeconds = ticks / 20L;
        long days = totalSeconds / 86400;
        long hours = (totalSeconds % 86400) / 3600;
        long minutes = (totalSeconds % 3600) / 60;

        if (days > 0) {
            return days + " дн. " + hours + " ч. " + minutes + " мин.";
        }
        return hours + " ч. " + minutes + " мин.";
    }

    private ItemStack createItem(Material mat, String name, List<String> loreLines) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(text(name));
            List<Component> lore = new ArrayList<>();
            for (String line : loreLines) {
                lore.add(text(line));
            }
            meta.lore(lore);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            item.setItemMeta(meta);
        }
        return item;
    }

    private void openStatsMenu(Player viewer, Player target) {
        Inventory inv = Bukkit.createInventory(new StatsMenuHolder(), 27, text("<#9b4dca><bold>Статистика</bold> <dark_gray>» <#d8a6ff>" + target.getName()));

        ItemStack darkGlass = createItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        ItemStack purpleGlass = createItem(Material.PURPLE_STAINED_GLASS_PANE, " ", List.of());

        for (int i = 0; i < 27; i++) {
            inv.setItem(i, darkGlass);
        }
        int[] purpleSlots = {0, 8, 9, 17, 18, 26};
        for (int slot : purpleSlots) {
            inv.setItem(slot, purpleGlass);
        }

        // 1. Голова игрока (слот 11)
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (head.getItemMeta() instanceof SkullMeta skullMeta) {
            skullMeta.setOwningPlayer(target);
            skullMeta.displayName(text("<#d8a6ff><bold>Профиль игрока " + target.getName()));
            skullMeta.lore(List.of(
                    text(""),
                    text("<gray>Сервер: <#9b4dca>MuffetCraft"),
                    text("<gray>Ванильный опыт: <white>" + target.getLevel() + " ур.")
            ));
            head.setItemMeta(skullMeta);
        }
        inv.setItem(11, head);

        // 2. Уровень из плагина MuffetLevel (слот 12)
        int lvl = 1;
        int xp = 0;
        Plugin levelPlugin = Bukkit.getPluginManager().getPlugin("MuffetLevel");
        if (levelPlugin != null) {
            lvl = target.getPersistentDataContainer().getOrDefault(new NamespacedKey(levelPlugin, "profile_level"), PersistentDataType.INTEGER, 1);
            xp = target.getPersistentDataContainer().getOrDefault(new NamespacedKey(levelPlugin, "profile_xp"), PersistentDataType.INTEGER, 0);
        }
        int req = lvl * 100;

        inv.setItem(12, createItem(
                Material.EXPERIENCE_BOTTLE,
                "<#b565f2><bold>Уровень активности",
                List.of(
                        "",
                        "<gray>Текущий уровень: <#d8a6ff><bold>" + lvl + " ур.",
                        "<gray>Прогресс: <white>" + xp + " <gray>/ <white>" + req + " XP",
                        "",
                        "<dark_gray>Команда уровня: /level"
                )
        ));

        // 3. Время в игре (слот 13)
        inv.setItem(13, createItem(
                Material.CLOCK,
                "<#b565f2><bold>Время в игре",
                List.of(
                        "",
                        "<gray>Наиграно: <white>" + formatPlaytime(target)
                )
        ));

        // 4. Сломанные блоки (слот 14)
        inv.setItem(14, createItem(
                Material.DIAMOND_PICKAXE,
                "<#b565f2><bold>Добыча ресурсов",
                List.of(
                        "",
                        "<gray>Сломано блоков: <white>" + getTotalBlocksBroken(target)
                )
        ));

        // 5. Убитые сущности (слот 15)
        int mobKills = target.getStatistic(Statistic.MOB_KILLS);
        int playerKills = target.getStatistic(Statistic.PLAYER_KILLS);
        inv.setItem(15, createItem(
                Material.NETHERITE_SWORD,
                "<#b565f2><bold>Боевая статистика",
                List.of(
                        "",
                        "<gray>Убито мобов: <white>" + mobKills,
                        "<gray>Убито игроков: <white>" + playerKills,
                        "<gray>Всего убийств: <#d8a6ff>" + (mobKills + playerKills)
                )
        ));

        viewer.openInventory(inv);
        viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Команда доступна только игрокам!");
            return true;
        }

        Player target = player;
        if (args.length >= 1) {
            target = Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                player.sendMessage(text("<#9b4dca><bold>MuffetCraft</bold> <dark_gray>» <red>Игрок не найден в сети!"));
                return true;
            }
        }

        openStatsMenu(player, target);
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(name -> name.toLowerCase().startsWith(args[0].toLowerCase()))
                    .toList();
        }
        return List.of();
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof StatsMenuHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof StatsMenuHolder) {
            event.setCancelled(true);
        }
    }
}
