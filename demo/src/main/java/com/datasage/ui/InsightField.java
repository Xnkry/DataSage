package com.datasage.ui;

import javafx.animation.AnimationTimer;
import javafx.beans.property.*;
import javafx.scene.canvas.*;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;

/** Native 3D projection with spring-smoothed mouse parallax. No network or WebGL dependency. */
public final class InsightField extends Pane {
    private final Canvas canvas = new Canvas();
    private final BooleanProperty reducedMotion = new SimpleBooleanProperty();
    private double targetX, targetY, mouseX, mouseY;
    private long start, previous;
    private final AnimationTimer timer = new AnimationTimer() {
        @Override public void handle(long now) {
            if (now - previous < 33_000_000) return; previous = now;
            if (start == 0) start = now;
            mouseX += (targetX - mouseX) * .07; mouseY += (targetY - mouseY) * .07;
            draw((now - start) / 1_000_000_000.0);
        }
    };
    public InsightField() {
        getChildren().add(canvas); setMouseTransparent(true); setMinHeight(200); setPrefHeight(240);
        setAccessibleText("Decorative orbiting data constellation");
        sceneProperty().addListener((o, old, scene) -> { if (scene == null) timer.stop(); else if (!reducedMotion.get()) timer.start(); });
        reducedMotion.addListener((o, old, value) -> { if (value) { timer.stop(); draw(0); } else if (getScene() != null) timer.start(); });
    }
    public BooleanProperty reducedMotionProperty() { return reducedMotion; }
    public void pointer(double x, double y) { targetX = Math.max(-1, Math.min(1, x)); targetY = Math.max(-1, Math.min(1, y)); }
    public void stop() { timer.stop(); reducedMotion.unbind(); }
    @Override protected void layoutChildren() { canvas.setWidth(getWidth()); canvas.setHeight(getHeight()); draw(0); }
    private void draw(double time) {
        double w = getWidth(), h = getHeight(); if (w < 1 || h < 1) return;
        var g = canvas.getGraphicsContext2D(); g.clearRect(0, 0, w, h);
        // A soft lens bends the grid around the pointer.
        double focusX = (1 + mouseX) * w / 2, focusY = (1 + mouseY) * h / 2;
        g.setLineWidth(.8);
        for (int y = -32; y <= h + 32; y += 32) {
            double previousX = 0, previousY = 0;
            for (int x = -32; x <= w + 32; x += 32) {
                double dx = x - focusX, dy = y - focusY;
                double pull = reducedMotion.get() ? 0 : Math.exp(-(dx * dx + dy * dy) / 12500);
                double sx = x + dx * pull * .32, sy = y + dy * pull * .32;
                g.setStroke(Color.rgb(49, 133, 255, .075 + pull * .2));
                if (x > -32) g.strokeLine(previousX, previousY, sx, sy);
                if (y > -32) {
                    double above = reducedMotion.get() ? 0 : Math.exp(-(dx * dx + (dy-32)*(dy-32)) / 12500);
                    g.strokeLine(x + dx * above * .32, y-32 + (dy-32) * above * .32, sx, sy);
                }
                previousX = sx; previousY = sy;
            }
        }
        double spin = reducedMotion.get() ? .3 : time * .085 + mouseX * .25;
        double tilt = reducedMotion.get() ? .22 : .22 + mouseY * .14;
        // Two constellations leave the center readable while giving the hero depth.
        for (int side = 0; side < 2; side++) {
            double cx = side == 0 ? w * .12 : w * .88, cy = h * .53, radius = Math.min(h * .48, w * .17);
            for (int ring = -3; ring <= 3; ring++) {
                double latitude = ring * Math.PI / 9, px = 0, py = 0;
                for (int i = 0; i <= 32; i++) {
                    double a = i * Math.PI * 2 / 32 + spin * (side == 0 ? 1 : -.8);
                    double x = Math.cos(latitude) * Math.sin(a), z = Math.cos(latitude) * Math.cos(a);
                    double y = Math.sin(latitude) + z * tilt;
                    double depth = 1 + z * .16;
                    double sx = cx + x * radius * depth, sy = cy + y * radius * .75;
                    double alpha = .10 + (z + 1) * .19;
                    if (i > 0) { g.setStroke(Color.rgb(49,133,255, alpha * .28)); g.setLineWidth(.8); g.strokeLine(px, py, sx, sy); }
                    g.setFill(Color.rgb(32, side == 0 ? 117 : 159, side == 0 ? 234 : 142, alpha));
                    double size = 1.5 + (z + 1) * 1.2; g.fillOval(sx-size/2,sy-size/2,size,size); px=sx; py=sy;
                }
            }
            g.setStroke(Color.rgb(49,133,255,.12)); g.strokeOval(cx-radius*1.17,cy-radius*.9,radius*2.34,radius*1.8);
        }
        for (int i = 0; i < 28; i++) {
            double x = (i * 137.51 % 997) / 997 * w;
            double y = h * (.1 + .8 * ((i * 67.2 % 101) / 101)) + (reducedMotion.get() ? 0 : Math.sin(time * .3 + i) * 5);
            g.setFill(Color.rgb(40,112,205,.12 + .10 * Math.sin(i + time * .2))); g.fillOval(x,y,2,2);
        }
    }
}
