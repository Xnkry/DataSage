package com.datasage.ui;

import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.*;

/** Small consistent stroke icons instead of font-dependent symbols. */
public final class StudioIcon extends Pane {
    private String kind = "";
    public StudioIcon() { setMinSize(18,18); setPrefSize(18,18); setMaxSize(18,18); setMouseTransparent(true); }
    public String getKind() { return kind; }
    public void setKind(String value) {
        kind = value;
        String data = switch(value) {
            case "plus" -> "M9 3 V15 M3 9 H15";
            case "upload" -> "M9 12 V2 M5 6 L9 2 L13 6 M3 11 V16 H15 V11";
            case "chat" -> "M3 3 H15 V12 H8 L4 16 V12 H3 Z M6 7 H12 M6 9 H10";
            case "grid" -> "M2 2 H7 V7 H2 Z M11 2 H16 V7 H11 Z M2 11 H7 V16 H2 Z M11 11 H16 V16 H11 Z";
            case "table" -> "M2 3 H16 V15 H2 Z M2 7 H16 M7 3 V15 M2 11 H16";
            case "history" -> "M3 7 A6 6 0 1 1 3 12 M2 2 V7 H7 M9 5 V9 L12 11";
            case "arrow" -> "M4 9 H14 M10 5 L14 9 L10 13";
            case "spark" -> "M9 1 L11 7 L17 9 L11 11 L9 17 L7 11 L1 9 L7 7 Z";
            case "logout" -> "M7 2 H2 V16 H7 M6 9 H16 M12 5 L16 9 L12 13";
            default -> "M9 2 A7 7 0 1 0 9 16 A7 7 0 1 0 9 2 M9 5 V10 M9 12 V13";
        };
        SVGPath path = new SVGPath(); path.setContent(data); path.setFill(Color.TRANSPARENT);
        path.setStroke(Color.web("#46638a")); path.setStrokeWidth(1.45); path.setStrokeLineCap(StrokeLineCap.ROUND); path.setStrokeLineJoin(StrokeLineJoin.ROUND);
        getChildren().setAll(path);
    }
}
