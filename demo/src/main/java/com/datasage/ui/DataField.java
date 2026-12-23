package com.datasage.ui;

import javafx.animation.AnimationTimer;
import javafx.beans.property.*;
import javafx.scene.canvas.*;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;

/** A lightweight projected data globe: native Canvas, no web view or JavaScript. */
public final class DataField extends Pane {
    private final Canvas canvas = new Canvas();
    private final BooleanProperty reducedMotion = new SimpleBooleanProperty();
    private double pointerX, pointerY;
    private long firstFrame;
    private final AnimationTimer timer = new AnimationTimer() {
        @Override public void handle(long now) {
            if (firstFrame == 0) firstFrame = now;
            draw((now - firstFrame) / 1_000_000_000.0);
        }
    };
    public DataField() {
        getChildren().add(canvas); setMinHeight(250); setPrefHeight(330);
        setAccessibleText("Animated globe of connected data points");
        setOnMouseMoved(event -> { pointerX = (event.getX() / Math.max(1, getWidth()) - .5) * .3; pointerY = (event.getY() / Math.max(1, getHeight()) - .5) * .16; });
        setOnMouseExited(event -> { pointerX = pointerY = 0; });
        reducedMotion.addListener((obs, oldValue, value) -> { if (value) { timer.stop(); draw(0); } else timer.start(); });
        sceneProperty().addListener((obs, previous, current) -> { if (current == null) timer.stop(); else if (!reducedMotion.get()) timer.start(); });
    }
    public BooleanProperty reducedMotionProperty() { return reducedMotion; }
    public void stop() { timer.stop(); reducedMotion.unbind(); }
    @Override protected void layoutChildren() { canvas.setWidth(getWidth()); canvas.setHeight(getHeight()); draw(0); }
    private void draw(double time) {
        double width = canvas.getWidth(), height = canvas.getHeight();
        if (width <= 0 || height <= 0) return;
        GraphicsContext g = canvas.getGraphicsContext2D(); g.clearRect(0, 0, width, height);
        double radius = Math.min(width * .32, height * .40), cx = width / 2, cy = height / 2;
        g.setStroke(Color.web("#e5ecfa")); g.setLineWidth(1);
        g.strokeOval(cx-radius*1.25,cy-radius*1.25,radius*2.5,radius*2.5);
        g.strokeOval(cx-radius*1.40,cy-radius*.47,radius*2.8,radius*.94);
        double angle = reducedMotion.get() ? .4 : time * .13 + pointerX;
        for (int ring = -4; ring <= 4; ring++) {
            double lat = ring * Math.PI / 11, previousX = 0, previousY = 0;
            for (int point = 0; point <= 28; point++) {
                double longitude = point * Math.PI * 2 / 28 + angle;
                double x = Math.cos(lat) * Math.sin(longitude), z = Math.cos(lat) * Math.cos(longitude);
                double y = Math.sin(lat) * .96 + z * (.18 + (reducedMotion.get() ? 0 : pointerY));
                double px = cx + radius * x, py = cy + radius * y;
                double alpha = .17 + (z + 1) * .32;
                if (point > 0) { g.setStroke(Color.rgb(49,133,255,alpha*.25)); g.strokeLine(previousX,previousY,px,py); }
                double size = 2.2 + (z + 1) * 1.1;
                g.setFill(Color.rgb(49,133,255,alpha)); g.fillOval(px-size/2,py-size/2,size,size);
                previousX = px; previousY = py;
            }
        }
        double phase = reducedMotion.get() ? 0 : time * .5;
        double[][] satellites = {{-.98,-.58},{.98,-.30},{.81,.88}};
        String[] colors = {"#b5e8cd", "#c7baff", "#ffbfaa"};
        for (int i=0;i<3;i++) {
            double x=cx+radius*satellites[i][0], y=cy+radius*satellites[i][1]+Math.sin(phase+i)*5;
            g.setFill(Color.web(colors[i], .25)); g.fillOval(x-14,y-14,28,28);
            g.setFill(Color.web(colors[i])); g.fillOval(x-5,y-5,10,10);
        }
    }
}
