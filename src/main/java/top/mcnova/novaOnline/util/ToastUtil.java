package top.mcnova.novaOnline.util;

import net.md_5.bungee.api.ChatColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.advancement.Advancement;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import top.mcnova.novaOnline.Main;

import java.util.UUID;

public class ToastUtil {
    private final JavaPlugin plugin;

    public ToastUtil(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void showToast(Player player, String icon, String message, Style style) {
        // 1.21+ 要求资源路径全小写，自动转换兼容旧配置中的大写 Material 名
        new Toast(new NamespacedKey(plugin, UUID.randomUUID().toString()), icon.toLowerCase(java.util.Locale.ENGLISH), ChatColor.translateAlternateColorCodes('&', message), style).start(player);
    }

    public void showToast(Player player, Material icon, String message, Style style) {
        showToast(player, icon.name().toLowerCase(), message, style);
    }


    private class Toast {
        private final NamespacedKey key;
        private final String icon;
        private final String message;
        private final Style style;
        private Advancement advancement;

        public Toast(NamespacedKey key, String icon, String message, Style style) {
            this.key = key;
            this.icon = icon;
            this.message = message;
            this.style = style;
            createAdvancement();
        }

        public void start(Player player) {
            grantAdvancement(player);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                revokeAdvancement(player);
            }, 20);
        }

        private void createAdvancement() {
            advancement = Bukkit.getUnsafe().loadAdvancement(key, "{\n" +
                    "    \"criteria\": {\n" +
                    "        \"trigger\": {\n" +
                    "            \"trigger\": \"minecraft:impossible\"\n" +
                    "        }\n" +
                    "    },\n" +
                    "    \"display\": {\n" +
                    "        \"icon\": {\n" +
                    "            \"id\": \"minecraft:" + icon + "\"\n" +
                    "        },\n" +
                    "        \"title\": {\n" +
                    "            \"text\": \"" + message.replace("|", "\n") + "\"\n" +
                    "        },\n" +
                    "        \"description\": {\n" +
                    "            \"text\": \"\"\n" +
                    "        },\n" +
                    "        \"background\": \"minecraft:textures/gui/advancements/backgrounds/adventure.png\",\n" +
                    "        \"frame\": \"" + style.toString().toLowerCase() + "\",\n" +
                    "        \"announce_to_chat\": false,\n" +
                    "        \"show_toast\": true,\n" +
                    "        \"hidden\": true\n" +
                    "    },\n" +
                    "    \"requirements\": [\n" +
                    "        [\n" +
                    "            \"trigger\"\n" +
                    "        ]\n" +
                    "    ]\n" +
                    "}");
        }

        private void grantAdvancement(Player player) {
            player.getAdvancementProgress(advancement).awardCriteria("trigger");
        }

        private void revokeAdvancement(Player player) {
            player.getAdvancementProgress(advancement).revokeCriteria("trigger");
        }

    }

    public enum Style {
        GOAL,
        TASK,
        CHALLENGE;

        public static Style fromString(String name) {
            for (Style style : values()) {
                if (style.name().equalsIgnoreCase(name)) {
                    return style;
                }
            }
            return null;
        }
    }


}
