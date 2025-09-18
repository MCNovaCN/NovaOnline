package top.mcnova.novaOnline.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

public final class Components {
    public static Component mm(String miniMessageString, TagResolver... resolvers) { // mm, short for MiniMessage
        return MiniMessage.miniMessage().deserialize(miniMessageString, resolvers);
    }

}