package com.gmnh.desktop;

import com.gmnh.desktop.ui.DesktopAppFrame;

import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

/** GMNH 独立桌面版入口。用法：java -jar gmnh-desktop.jar [--screenshot 路径]。 */
public final class GmnhDesktopMain {
    private GmnhDesktopMain() {}

    public static void main(String[] args) {
        String screenshot = null;
        String initialTab = null;
        String initialView = null;
        String isoCut = null;
        int isoLayer = -1;
        boolean isoEdit = false;
        for (int i = 0; i < args.length - 1; i++) {
            if ("--screenshot".equals(args[i])) screenshot = args[i + 1];
            if ("--tab".equals(args[i])) initialTab = args[i + 1];
            if ("--view".equals(args[i])) initialView = args[i + 1];
            if ("--iso-cut".equals(args[i])) isoCut = args[i + 1];
            if ("--iso-layer".equals(args[i])) { try { isoLayer = Integer.parseInt(args[i + 1]); } catch (Exception ignored) {} }
        }
        for (String a : args) if ("--iso-edit".equals(a)) isoEdit = true;
        final String shot = screenshot;
        final String tab = initialTab;
        final String view = initialView;
        final String isoCutArg = isoCut;
        final int isoLayerArg = isoLayer;
        final boolean isoEditArg = isoEdit;
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            UIManager.put("TabbedPane.background", new java.awt.Color(13, 28, 33));
            UIManager.put("TabbedPane.foreground", new java.awt.Color(217, 231, 223));
            UIManager.put("TabbedPane.selected", new java.awt.Color(16, 38, 43));
            UIManager.put("TabbedPane.contentAreaColor", new java.awt.Color(13, 28, 33));
            UIManager.put("OptionPane.background", new java.awt.Color(13, 28, 33));
            UIManager.put("Panel.background", new java.awt.Color(13, 28, 33));
        } catch (Exception ignored) {}
        SwingUtilities.invokeLater(() -> {
            DesktopAppFrame frame = new DesktopAppFrame();
            frame.setVisible(true);
            frame.toFront();
            frame.requestFocus();
            if (view != null) {
                try {
                    frame.session().renderer.setViewMode(com.gmnh.desktop.render.PerspectiveRenderer.ViewMode.valueOf(view.toUpperCase(java.util.Locale.ROOT)));
                    frame.session().refreshTarget();
                    frame.showTab("game");
                } catch (Exception ignored) {}
            }
            if (tab != null) frame.showTab(tab);
            if (isoCutArg != null || isoLayerArg >= 0 || isoEditArg) {
                var ir = frame.isoInspectPanel().renderer();
                var axis = isoCutArg == null ? ir.cutAxis() : com.gmnh.desktop.render.IsometricRenderer.CutAxis.valueOf(isoCutArg.toUpperCase(java.util.Locale.ROOT));
                frame.isoInspectPanel().setInspectionState(axis, isoLayerArg < 0 ? ir.cutLayer() : isoLayerArg, isoEditArg);
                frame.showTab("game");
            }
            System.out.println("GMNH Desktop ready: " + frame.session().content.summary());
            if (shot != null) {
                File out = new File(shot);
                if (out.getParentFile() != null) out.getParentFile().mkdirs();
                Timer timer = new Timer(1600, e -> {
                    try { frame.saveScreenshot(out); System.out.println("GMNH screenshot: " + out.getAbsolutePath()); }
                    catch (Exception ex) { ex.printStackTrace(); }
                    frame.dispose();
                    System.exit(0);
                });
                timer.setRepeats(false);
                timer.start();
            }
        });
    }
}
