/*
 * SoundSwitcher - A system tray audio output switcher for Linux.
 * Copyright (C) 2026 Marcin Wieczorek
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package pl.cbs;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static java.lang.Math.min;

public class AudioTraySwitcher {

    private static final Properties config = new Properties();
    private static final String CONFIG_PATH = Paths.get(System.getProperty("user.home"), ".config", "soundswitcher", "config.properties").toString();
    private static final Font UBUNTU_FONT = new Font("Dialog", Font.PLAIN, 18);
    public static final String PACTL = "pactl";
    private static JPopupMenu swingMenu;

    static void main(String[] args) {
        // Obsługa przełączania przyciskiem (argument --next)
        if (args.length > 0 && args[0].equals("--next")) {
            cycleNextSink();
            return;
        }

        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");

        if (!SystemTray.isSupported()) return;

        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception _) {
        }

        final SystemTray tray = SystemTray.getSystemTray();
        TrayIcon trayIcon = new TrayIcon(loadTrayImage(), "Sound Switcher");
        trayIcon.setImageAutoSize(false);

        swingMenu = new JPopupMenu();

        trayIcon.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.getButton() == MouseEvent.BUTTON1) {
                    rebuildSwingMenu();
                    JDialog dialog = new JDialog();
                    dialog.setUndecorated(true);
                    dialog.setSize(0, 0);
                    dialog.setLocation(e.getX(), e.getY());
                    dialog.setVisible(true);
                    swingMenu.show(dialog, 0, 0);

                    swingMenu.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {
                        public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent e) {
                            // we don't need that
                        }

                        public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent e) {
                            dialog.dispose();
                        }

                        public void popupMenuCanceled(javax.swing.event.PopupMenuEvent e) {
                            dialog.dispose();
                        }
                    });
                }
            }
        });

        try {
            tray.add(trayIcon);
        } catch (AWTException e) {//ignore
        }
    }

    private static void cycleNextSink() {
        List<String[]> sinks = getSinks();
        String activeId = getActiveSinkId();

        for (int i = 0; i < sinks.size(); i++) {
            if (sinks.get(i)[0].equals(activeId)) {
                // Wybieramy następny element (z zapętleniem)
                int nextIndex = (i + 1) % sinks.size();
                setSink(sinks.get(nextIndex)[0]);
                return;
            }
        }
        // Jeśli nie znaleziono aktywnego na liście, ustaw pierwszy lepszy
        if (!sinks.isEmpty()) setSink(sinks.getFirst()[0]);
    }

    private static String getActiveSinkId() {
        try {
            Process p = new ProcessBuilder(PACTL, "get-default-sink").start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String name = r.readLine();
            if (name != null) {
                // Musimy znaleźć ID odpowiadające tej nazwie
                for (String[] sink : getSinks()) {
                    if (sink[1].equals(name)) return sink[0];
                }
            }
        } catch (Exception e) {//ignore
        }
        return "";
    }

    private static Image loadTrayImage() {
        try {
            java.net.URL imageURL = AudioTraySwitcher.class.getResource("/icon2.png");
            if (imageURL != null) {
                ImageIcon icon = new ImageIcon(imageURL);

                // Pobieramy rozmiar zalecany przez systemowy zasobnik
                Dimension trayIconSize = SystemTray.getSystemTray().getTrayIconSize();
                int width = (int) trayIconSize.getWidth();
                int height = (int) trayIconSize.getHeight();

                // Skalujemy obraz do rozmiaru akceptowanego przez Ubuntu
                return icon.getImage().getScaledInstance(min(16, width), min(16, height), Image.SCALE_SMOOTH);
            }
        } catch (Exception e) {
            System.err.println("Błąd ładowania ikony: " + e.getMessage());
        }
        return createFallbackImage();
    }

    private static void rebuildSwingMenu() {
        swingMenu.removeAll();
        loadConfig();

        List<String[]> sinks = getSinks();
        String activeId = getActiveSinkId();

        for (String[] sink : sinks) {
            String technicalName = sink[1];
            String displayName = config.getProperty(technicalName);

            if (displayName == null) {
                displayName = technicalName.replace("alsa_output.", "").replace("_", " ");
            }

            // Oznaczenie aktywnego elementu
            boolean isActive = sink[0].equals(activeId);
            String prefix = isActive ? "● " : "   ";

            JMenuItem item = new JMenuItem(prefix + displayName);
            item.setFont(isActive ? UBUNTU_FONT.deriveFont(Font.BOLD) : UBUNTU_FONT);
            item.addActionListener(_ -> setSink(sink[0]));
            swingMenu.add(item);
        }

        swingMenu.addSeparator();
        JMenuItem exitItem = new JMenuItem("Zamknij");
        exitItem.setFont(UBUNTU_FONT);
        exitItem.addActionListener(_ -> System.exit(0));
        swingMenu.add(exitItem);
    }

    private static List<String[]> getSinks() {
        List<String[]> sinks = new ArrayList<>();
        try {
            Process p = new ProcessBuilder(PACTL, "list", "short", "sinks").start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = r.readLine()) != null) {
                String[] parts = line.split("\t");
                if (parts.length >= 2) sinks.add(new String[]{parts[0], parts[1]});
            }
        } catch (Exception e) {//ignore
        }
        return sinks;
    }

    private static void setSink(String id) {
        try {
            new ProcessBuilder(PACTL, "set-default-sink", id).start();
            Process p = new ProcessBuilder(PACTL, "list", "short", "sink-inputs").start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = r.readLine()) != null) {
                String inputId = line.split("\t")[0];
                new ProcessBuilder(PACTL, "move-sink-input", inputId, id).start();
            }
        } catch (Exception e) {//ignore
        }
    }

    private static void loadConfig() {
        File file = new File(CONFIG_PATH);
        if (!file.exists()) {
            var _= file.getParentFile().mkdirs();
            return;
        }
        try (FileInputStream fis = new FileInputStream(file);
             InputStreamReader isr = new InputStreamReader(fis, StandardCharsets.UTF_8)) {
            config.load(isr);
        } catch (Exception e) {//ignore
        }
    }

    private static Image createFallbackImage() {
        BufferedImage bufferedImage = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = bufferedImage.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(new Color(0, 122, 255));
        g2.fillOval(4, 4, 24, 24);
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 18));
        g2.drawString("A", 9, 22);
        g2.dispose();
        return bufferedImage;
    }
}