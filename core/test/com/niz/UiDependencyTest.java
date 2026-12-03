package com.niz;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class UiDependencyTest {
    private static final Pattern GAME_IMPORT = Pattern.compile(
            "(?m)^\\s*import\\s+(?:static\\s+)?(com\\.niz\\.(?:game\\.(?:component|system)|world\\.map)\\.[\\w.*]+)\\s*;");

    // InventoryScreen still draws the indexed sprite pass and checks
    // the overworld's menu state. Limit these rendering exceptions to this file.
    private static final Set<String> HUD_IMPORTS = Set.of("com.niz.game.system.MapRenderSystem",
            "com.niz.game.system.SpriteAnimationSystem",
            "com.niz.world.map.OverworldSystem");

    @Test
    void uiUsesGameInterfaces() throws IOException {
        File root = new File("src/com/niz/ui");
        assertTrue(root.isDirectory(), root.getAbsolutePath());
        List<String> violations = new ArrayList<>();
        inspect(root, "", violations);
        assertTrue(violations.isEmpty(), violations.toString());
    }

    private void inspect(File directory, String prefix, List<String> violations) throws IOException {
        File[] files = directory.listFiles();
        assertNotNull(files);
        for (File file : files) {
            String path = prefix + file.getName();
            if (file.isDirectory()) {
                inspect(file, path + "/", violations);
            } else if (path.endsWith(".java")) {
                try (Scanner scanner = new Scanner(file, "UTF-8").useDelimiter("\\A")) {
                    Matcher imports = GAME_IMPORT.matcher(scanner.hasNext() ? scanner.next() : "");
                    while (imports.find()) {
                        if (path.equals("screens/InventoryScreen.java") && HUD_IMPORTS.contains(imports.group(1))) continue;
                        violations.add(path + " imports " + imports.group(1));
                    }
                }
            }
        }
    }
}
