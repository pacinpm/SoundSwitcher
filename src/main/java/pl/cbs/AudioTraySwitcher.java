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

import static java.lang.Math.max;

public class AudioTraySwitcher {
    private static final Properties config = new Properties();
    private static final String CONFIG_PATH = Paths.get(System.getProperty("user.home"), ".config", "soundswitcher", "config.properties").toString();
    private static final Font UBUNTU_FONT = new Font("Dialog", Font.PLAIN, 18);
    public static final String PACTL = "pactl";
    private static JPopupMenu swingMenu;
    private static TrayIcon trayIcon;
    private static String lastKnownSinkId = "";

    private AudioTraySwitcher() {
    }

    static void main(String[] args) {
        loadConfig();

        if (args.length > 0 && args[0].equals("--next")) {
            cycleNextSink();
            return;
        }

        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");

        if (!SystemTray.isSupported()) return;

        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception _) {//ignored
        }

        final SystemTray tray = SystemTray.getSystemTray();

        trayIcon = new TrayIcon(createDynamicIcon(""), "Sound Switcher");
        trayIcon.setImageAutoSize(true);

        updateTrayIcon();
        startWatcher();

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
                            //not used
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
        } catch (AWTException _) {//ignore
        }
    }

    private static void startWatcher() {
        Timer timer = new Timer(2000, _ -> {
            String currentId = getActiveSinkId();

            if (!currentId.equals(lastKnownSinkId)) {
                updateTrayIcon();
            }
        });
        timer.setRepeats(true);
        timer.start();
    }

    private static void updateTrayIcon() {
        if (trayIcon == null) return;

        String activeId = getActiveSinkId();
        lastKnownSinkId = activeId;
        String displayName = "?";

        for (String[] sink : getSinks()) {
            if (sink[0].equals(activeId)) {
                String technicalName = sink[1];
                displayName = config.getProperty(technicalName);
                if (displayName == null) {
                    displayName = technicalName;
                }
                break;
            }
        }

        trayIcon.setImage(createDynamicIcon(displayName));
        trayIcon.setToolTip("Audio: " + displayName);
    }

    private static Image createDynamicIcon(String text) {
        String iconChar = "\uD83C\uDFB5"; //  🎵
        int codePoint;

        if (text != null && !text.isBlank()) {
            String trimmed = text.trim();
            if (!trimmed.isEmpty()) {
                codePoint = trimmed.codePointAt(0);
                iconChar = new String(Character.toChars(codePoint));
            }
        }

        Font font = new Font("Display", Font.PLAIN, 32);

        BufferedImage tempImg = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gTemp = tempImg.createGraphics();
        gTemp.setFont(font);
        int size = textSize(gTemp, font, iconChar);
        gTemp.dispose();

        BufferedImage sourceImage = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = sourceImage.createGraphics();

        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);

        g2.setColor(Color.BLACK);
        g2.fillRect(0, 0, size, size);

        g2.setColor(Color.WHITE);
        g2.setFont(font);

        g2.drawString(iconChar, 0, size / 2 + 2);
        g2.dispose();

        return sourceImage.getScaledInstance(size, size, Image.SCALE_SMOOTH);
    }

    private static int textSize(Graphics2D graphics, Font font, String text) {
        FontMetrics metrics = graphics.getFontMetrics(font);
        int hgt = metrics.getHeight();
        int adv = metrics.stringWidth(text);
        Dimension size = new Dimension(adv + 2, hgt + 2);
        return max(size.width, size.height);
    }

    private static void cycleNextSink() {
        List<String[]> sinks = getSinks();
        String activeId = getActiveSinkId();

        for (int i = 0; i < sinks.size(); i++) {
            if (sinks.get(i)[0].equals(activeId)) {
                int nextIndex = (i + 1) % sinks.size();
                setSink(sinks.get(nextIndex)[0]);
                return;
            }
        }
        if (!sinks.isEmpty()) setSink(sinks.getFirst()[0]);
    }

    private static String getActiveSinkId() {
        try {
            Process p = new ProcessBuilder(PACTL, "get-default-sink").start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String name = r.readLine();
            if (name != null) {
                for (String[] sink : getSinks()) {
                    if (sink[1].equals(name)) return sink[0];
                }
            }
        } catch (Exception _) {//ignore
        }
        return "";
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

            boolean isActive = sink[0].equals(activeId);
            String prefix = isActive ? "● " : "   ";

            JMenuItem item = new JMenuItem(prefix + displayName);
            item.setFont(isActive ? UBUNTU_FONT.deriveFont(Font.BOLD) : UBUNTU_FONT);
            item.addActionListener(_ -> setSink(sink[0]));
            swingMenu.add(item);
        }

        swingMenu.addSeparator();
        JMenuItem exitItem = new JMenuItem("Close");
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
        } catch (Exception _) {//ignore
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

            SwingUtilities.invokeLater(AudioTraySwitcher::updateTrayIcon);

        } catch (Exception _) {//ignore
        }
    }

    private static void loadConfig() {
        File file = new File(CONFIG_PATH);
        if (!file.exists()) {
            var _ = file.getParentFile().mkdirs();
            return;
        }
        try (FileInputStream fis = new FileInputStream(file);
             InputStreamReader isr = new InputStreamReader(fis, StandardCharsets.UTF_8)) {
            config.load(isr);
        } catch (Exception _) {//ignore
        }
    }
}