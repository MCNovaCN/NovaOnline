package top.mcnova.novaOnline.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.advancement.Advancement;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 通过临时成就实现右上角弹窗提示。
 * <p>
 * 成就以 {@code persist = false} 加载，不会在服务器数据包目录里留下文件；
 * 相同内容的弹窗复用同一个成就，避免每次弹窗都往成就树里塞新条目。
 */
public final class ToastUtil {

    private static final String CRITERION = "trigger";
    private static final Pattern ITEM_ID = Pattern.compile("[a-z0-9._-]+(/[a-z0-9._-]+)*");

    private final JavaPlugin plugin;
    private final Map<String, Advancement> advancements = new ConcurrentHashMap<>();

    public ToastUtil(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void showToast(Player player, String icon, String message, Style style) {
        String itemId = icon.toLowerCase(Locale.ROOT);
        if (!ITEM_ID.matcher(itemId).matches()) {
            Logger.warn("弹窗图标 {} 不是合法的物品ID，已跳过", icon);
            return;
        }

        Advancement advancement = advancements.computeIfAbsent(
                itemId + '\n' + message + '\n' + style,
                cacheKey -> load(cacheKey, itemId, message, style)
        );
        if (advancement == null) {
            return;
        }

        player.getAdvancementProgress(advancement).awardCriteria(CRITERION);
        Bukkit.getScheduler().runTaskLater(
                plugin,
                () -> player.getAdvancementProgress(advancement).revokeCriteria(CRITERION),
                20L
        );
    }

    // Bukkit 至今没有公开的弹窗 API，只能走 UnsafeValues 临时注册成就
    @SuppressWarnings("deprecation")
    private Advancement load(String cacheKey, String itemId, String message, Style style) {
        NamespacedKey key = new NamespacedKey(plugin, "toast/" + UUID.nameUUIDFromBytes(cacheKey.getBytes(StandardCharsets.UTF_8)));
        try {
            return Bukkit.getUnsafe().loadAdvancement(key, buildJson(itemId, message, style), false);
        } catch (Exception e) {
            Logger.error("无法创建弹窗提示 {}", message, e);
            return null;
        }
    }

    private static String buildJson(String itemId, String message, Style style) {
        // 换行用 | 表示，保持与旧配置兼容
        Component title = LegacyComponentSerializer.legacyAmpersand().deserialize(message.replace("|", "\n"));
        return """
                {
                  "criteria": { "%1$s": { "trigger": "minecraft:impossible" } },
                  "requirements": [["%1$s"]],
                  "display": {
                    "icon": { "id": "minecraft:%2$s" },
                    "title": %3$s,
                    "description": { "text": "" },
                    "background": "minecraft:textures/gui/advancements/backgrounds/adventure.png",
                    "frame": "%4$s",
                    "announce_to_chat": false,
                    "show_toast": true,
                    "hidden": true
                  }
                }
                """.formatted(CRITERION, itemId, GsonComponentSerializer.gson().serialize(title), style.frame());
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

        String frame() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
