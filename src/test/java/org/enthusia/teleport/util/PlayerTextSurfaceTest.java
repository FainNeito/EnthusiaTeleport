package org.enthusia.teleport.util;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class PlayerTextSurfaceTest {
    @Test
    void pluginOwnedDisplaySitesDoNotReintroduceRawLegacySendsOrInventoryText() throws Exception {
        // Operator text and fixed click metadata have explicit routes. Keep new default literals on the palette path.
        var legacySendOrGui = Pattern.compile(
                "\\.sendMessage\\(\\s*\\\"|\\.spigot\\(\\)\\.sendMessage\\(|\\.setDisplayName\\(|\\.setLore\\(|"
                + "\\b(?:msg|messages|getMessages\\(\\))\\.color\\(");
        var source = Path.of("src/main/java/org/enthusia/teleport");
        assertTrue(Files.isDirectory(source));
        int checked = 0;
        try (var stream = Files.walk(source)) {
            for (Path file : stream.filter(p -> p.toString().endsWith(".java")).toList()) {
                var java = Files.readString(file);
                assertFalse(legacySendOrGui.matcher(java).find(), file.toString());
                checked++;
            }
        }
        assertTrue(checked >= 65);
    }
}
