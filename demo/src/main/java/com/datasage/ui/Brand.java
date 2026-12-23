package com.datasage.ui;

import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.*;

/** Native, resolution-independent mark, shared by both FXML views. */
public final class Brand extends HBox {
    public Brand() {
        setSpacing(10); setAlignment(Pos.CENTER_LEFT);
        SVGPath tile = new SVGPath();
        tile.setContent("M18 1 L33 9 L33 27 L18 35 L3 27 L3 9 Z");
        tile.setFill(Color.web("#282d35")); tile.getStyleClass().add("brand-tile");
        SVGPath bars = new SVGPath();
        bars.setContent("M10 17 H13 V23 H10 Z M16 12 H19 V25 H16 Z M22 15 H25 V21 H22 Z");
        bars.setFill(Color.WHITE); bars.getStyleClass().add("brand-bars");
        Circle dot = new Circle(27, 7, 4, Color.web("#3185ff"));
        Label wordmark = new Label("datasage"); wordmark.getStyleClass().add("wordmark");
        getChildren().addAll(new Group(tile, bars, dot), wordmark);
    }
}
