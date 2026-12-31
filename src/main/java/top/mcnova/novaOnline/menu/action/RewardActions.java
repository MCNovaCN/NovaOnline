package top.mcnova.novaOnline.menu.action;

import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.menu.RewardMenuPrompt;
import top.mcnova.novaOnline.util.Logger;
import top.mcnova.novaOnline.util.ToastUtil;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import static top.mcnova.novaOnline.util.Components.mm;

/**
 * 把 rewards.yml 中的动作文本编译成可执行动作。
 * <p>
 * 所有格式校验都在加载期完成：非法的行会输出带奖励ID的警告并被跳过，
 * 而不是等玩家点击时才抛异常。
 */
public final class RewardActions {

    private final Main plugin;

    public RewardActions(Main plugin) {
        this.plugin = plugin;
    }

    public Consumer<Player> compile(String context, List<String> lines) {
        List<Consumer<Player>> steps = new ArrayList<>();
        for (String line : lines) {
            if (line == null || line.isBlank()) {
                continue;
            }
            Consumer<Player> step = parse(context, line.trim());
            if (step != null) {
                steps.add(step);
            }
        }
        if (steps.isEmpty()) {
            return null;
        }
        return player -> {
            RuntimeException failure = null;
            for (Consumer<Player> step : steps) {
                try {
                    step.accept(player);
                } catch (RuntimeException e) {
                    if (failure == null) failure = new IllegalStateException("奖励动作执行失败：" + context);
                    failure.addSuppressed(e);
                }
            }
            if (failure != null) throw failure;
        };
    }
    private Consumer<Player> parse(String context, String line) {
        if (line.equalsIgnoreCase("close")) {
            return HumanEntity::closeInventory;
        }

        int separator = line.indexOf(':');
        if (separator <= 0) {
            warn(context, line, "缺少 `类型:参数` 分隔符");
            return null;
        }

        String type = line.substring(0, separator).toLowerCase(Locale.ROOT);
        String argument = line.substring(separator + 1);

        return switch (type) {
            case "give" -> give(context, line, argument);
            case "command", "console" -> player -> {
                String command = withPlayerName(argument, player);
                boolean accepted = type.equals("command") ? player.performCommand(command)
                        : plugin.getServer().dispatchCommand(plugin.getServer().getConsoleSender(), command);
                if (!accepted) throw new IllegalStateException("服务器未接受奖励指令");
            };
            case "message" -> player -> player.sendMessage(render(argument, player));
            case "broadcast" -> player -> plugin.getServer().broadcast(render(argument, player)
                    .append(Component.space())
                    .append(RewardMenuPrompt.button()));
            case "actionbar" -> player -> player.sendActionBar(render(argument, player));
            case "sound" -> sound(context, line, argument);
            case "title" -> title(context, line, argument);
            case "toast" -> toast(context, line, argument);
            default -> {
                warn(context, line, "未知的动作类型 " + type);
                yield null;
            }
        };
    }

    private Consumer<Player> give(String context, String line, String argument) {
        String[] parts = argument.trim().split("\\s+");
        if (parts.length != 2) {
            warn(context, line, "格式应为 give:<物品> <数量>");
            return null;
        }
        Material material = Material.matchMaterial(parts[0]);
        if (material == null || !material.isItem()) {
            warn(context, line, "无效的物品 " + parts[0]);
            return null;
        }
        Integer amount = parseInt(parts[1]);
        if (amount == null || amount <= 0) {
            warn(context, line, "无效的数量 " + parts[1]);
            return null;
        }
        return player -> giveItem(player, new ItemStack(material, amount));
    }
    private Consumer<Player> sound(String context, String line, String argument) {
        String[] parts = argument.trim().split("\\s+");
        if (parts.length != 3) {
            warn(context, line, "格式应为 sound:<音效> <音量> <音调>");
            return null;
        }
        Float volume = parseFloat(parts[1]);
        Float pitch = parseFloat(parts[2]);
        if (volume == null || pitch == null) {
            warn(context, line, "音量与音调必须是数字");
            return null;
        }
        Key key;
        try {
            key = Key.key(normalizeSoundName(parts[0]));
        } catch (InvalidKeyException e) {
            warn(context, line, "无效的音效名 " + parts[0]);
            return null;
        }
        Sound sound = Sound.sound(key, Sound.Source.MASTER, volume, pitch);
        return player -> player.playSound(sound);
    }

    private Consumer<Player> title(String context, String line, String argument) {
        String[] parts = argument.split(":");
        if (parts.length != 5) {
            warn(context, line, "格式应为 title:<主标题>:<副标题>:<淡入毫秒>:<持续毫秒>:<淡出毫秒>，标题内不能含有冒号");
            return null;
        }
        Integer fadeIn = parseInt(parts[2]);
        Integer stay = parseInt(parts[3]);
        Integer fadeOut = parseInt(parts[4]);
        if (fadeIn == null || stay == null || fadeOut == null) {
            warn(context, line, "淡入、持续、淡出时间必须是整数毫秒");
            return null;
        }

        String main = parts[0];
        String subtitle = parts[1];
        Title.Times times = Title.Times.times(
                Duration.ofMillis(fadeIn), Duration.ofMillis(stay), Duration.ofMillis(fadeOut));
        return player -> player.showTitle(Title.title(render(main, player), render(subtitle, player), times));
    }
    private Consumer<Player> toast(String context, String line, String argument) {
        String[] parts = argument.split(":");
        if (parts.length != 3) {
            warn(context, line, "格式应为 toast:<图标>:<标题>:<样式>");
            return null;
        }
        ToastUtil.Style style = ToastUtil.Style.fromString(parts[2]);
        if (style == null) {
            warn(context, line, "未知的弹窗样式 " + parts[2] + "，可用值：GOAL / TASK / CHALLENGE");
            return null;
        }
        String icon = parts[0];
        String message = parts[1];
        return player -> plugin.getToastUtil().showToast(player, icon, message, style);
    }

    private static void giveItem(Player player, ItemStack item) {
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
        // 背包满时把剩余物品掉在脚下，否则奖励会静默丢失
        leftover.values().forEach(rest -> player.getWorld().dropItemNaturally(player.getLocation(), rest));
    }

    private static Component render(String text, Player player) {
        return mm(text, Placeholder.component("player_name", player.name()));
    }

    private static String withPlayerName(String text, Player player) {
        return text.replace("%player%", player.getName());
    }

    /**
     * 兼容旧版枚举名写法：{@code ENTITY_PLAYER_LEVELUP} 与 {@code entity.player.levelup} 都可用。
     */
    private static String normalizeSoundName(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains(".") ? lower : lower.replace('_', '.');
    }

    private static Integer parseInt(String text) {
        try {
            return Integer.valueOf(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Float parseFloat(String text) {
        try {
            return Float.valueOf(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void warn(String context, String line, String reason) {
        Logger.warn("奖励动作配置错误（{}）：{} —— {}", context, line, reason);
    }
}
