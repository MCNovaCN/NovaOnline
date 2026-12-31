package top.mcnova.novaOnline.manager;

import org.junit.jupiter.api.Test;

import java.net.URL;
import java.net.URLClassLoader;

import static org.junit.jupiter.api.Assertions.assertThrows;

class OptionalDependencyTest {
    @Test
    void serviceLoadsWithoutLuckPermsOnTheServer() throws Exception {
        URL classes = PlaytimePermissionService.class.getProtectionDomain().getCodeSource().getLocation();
        try (var loader = new URLClassLoader(new URL[]{classes}, getClass().getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.startsWith("net.luckperms.")) {
                    throw new ClassNotFoundException(name);
                }
                if (name.startsWith(PlaytimePermissionService.class.getName())) {
                    Class<?> loaded = findLoadedClass(name);
                    return loaded == null ? findClass(name) : loaded;
                }
                return super.loadClass(name, resolve);
            }
        }) {
            assertThrows(ClassNotFoundException.class, () -> loader.loadClass("net.luckperms.api.node.Node"));
            Class.forName(PlaytimePermissionService.class.getName(), true, loader);
        }
    }
}
