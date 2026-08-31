package top.mcnova.novaOnline.menu.model;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static top.mcnova.novaOnline.util.Components.mm;

/**
 * rewards.yml 中 icon 段的解析结果，lore 里的 {@code {status}} 会被当前状态文本替换。
 */
public record RewardIcon(
        Material material,
        int amount,
        String name,
        List<String> lore,
        Map<Enchantment, Integer> enchantments,
        Set<ItemFlag> flags
) {

    private static final String STATUS_PLACEHOLDER = "{status}";

    public RewardIcon {
        lore = List.copyOf(lore);
        enchantments = Map.copyOf(enchantments);
        flags = Set.copyOf(flags);
    }

    public ItemStack toItemStack(String statusText) {
        ItemStack item = new ItemStack(material, amount);
        item.editMeta(meta -> {
            meta.displayName(mm(name));
            meta.lore(renderLore(statusText));
            enchantments.forEach((enchantment, level) -> meta.addEnchant(enchantment, level, true));
            if (!flags.isEmpty()) {
                meta.addItemFlags(flags.toArray(ItemFlag[]::new));
            }
        });
        return item;
    }

    private List<Component> renderLore(String statusText) {
        List<Component> rendered = new ArrayList<>(lore.size());
        for (String line : lore) {
            if (STATUS_PLACEHOLDER.equals(line)) {
                if (statusText != null && !statusText.isEmpty()) {
                    rendered.add(mm(statusText));
                }
            } else if (line.isEmpty()) {
                rendered.add(Component.empty());
            } else {
                rendered.add(mm(line));
            }
        }
        return rendered;
    }
}
