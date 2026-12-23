package com.datasage.ui;

import javafx.scene.Group;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;

/** Local vector provider marks; no network requests are needed to display sign-in. */
public final class ProviderIcon extends Pane {
    private String provider = "";
    public ProviderIcon() {
        setMinSize(20, 20); setPrefSize(20, 20); setMaxSize(20, 20);
        setMouseTransparent(true);
    }
    public String getProvider() { return provider; }
    public void setProvider(String value) {
        provider = value;
        Group mark = new Group();
        if ("google".equals(value)) {
            mark.getChildren().addAll(
                path("#4285F4", "M21.6 12.23c0-.71-.06-1.39-.18-2.05H12v3.88h5.38a4.61 4.61 0 0 1-1.99 3.02v2.51h3.23c1.89-1.74 2.98-4.3 2.98-7.36z"),
                path("#34A853", "M12 22c2.7 0 4.96-.9 6.62-2.41l-3.23-2.51c-.9.6-2.05.96-3.39.96-2.6 0-4.8-1.76-5.59-4.12H3.07v2.59A10 10 0 0 0 12 22z"),
                path("#FBBC05", "M6.41 13.92A6 6 0 0 1 6.1 12c0-.67.11-1.32.31-1.92V7.49H3.07A10 10 0 0 0 2 12c0 1.61.39 3.14 1.07 4.51l3.34-2.59z"),
                path("#EA4335", "M12 5.96c1.47 0 2.79.5 3.83 1.5l2.87-2.87A9.62 9.62 0 0 0 12 2a10 10 0 0 0-8.93 5.49l3.34 2.59C7.2 7.72 9.4 5.96 12 5.96z"));
            mark.getTransforms().add(new javafx.scene.transform.Scale(20.0 / 24, 20.0 / 24));
        } else throw new IllegalArgumentException("Unknown provider icon");
        getChildren().setAll(mark);
    }
    private static SVGPath path(String color, String data) {
        SVGPath path = new SVGPath(); path.setContent(data); path.setFill(Color.web(color)); return path;
    }
}
