package com.datasage;

import com.datasage.auth.*;
import com.datasage.controller.*;
import javafx.animation.*;
import javafx.application.Application;
import javafx.beans.property.*;
import javafx.fxml.FXMLLoader;
import javafx.scene.*;
import javafx.scene.input.*;
import javafx.stage.Stage;
import javafx.util.Duration;
import java.io.IOException;
import java.util.concurrent.*;

public class Main extends Application {
    private final AuthService auth = new AuthService(new JdbcAuthRepository());
    private final Session session = new Session();
    private final BooleanProperty reducedMotion = new SimpleBooleanProperty(false);
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "datasage-accounts"); thread.setDaemon(true); return thread;
    });
    private Stage stage;
    private ViewController controller;
    private Timeline sessionCheck;
    @Override public void start(Stage stage) throws IOException {
        this.stage = stage;
        stage.setTitle("DataSage — Your data, in perspective");
        stage.setMinWidth(1040); stage.setMinHeight(740);
        Scene scene = new Scene(new javafx.scene.layout.StackPane(), 1260, 860);
        scene.getStylesheets().add(getClass().getResource("/com/datasage/theme.css").toExternalForm());
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> checkActivity());
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> checkActivity());
        stage.setScene(scene);
        showAuth("");
        sessionCheck = new Timeline(new KeyFrame(Duration.seconds(20), event -> {
            if ((controller instanceof DashboardController || controller instanceof WorkspaceController) && session.account().isEmpty()) showAuth("Your session expired. Please sign in again.");
        }));
        sessionCheck.setCycleCount(Animation.INDEFINITE); sessionCheck.play();
        stage.show();
    }
    private void checkActivity() {
        if ((controller instanceof DashboardController || controller instanceof WorkspaceController) && session.account().isEmpty()) showAuth("Your session expired. Please sign in again.");
        else session.touch();
    }
    public void showAuth(String message) {
        session.clear();
        AuthController view = (AuthController) load("auth.fxml");
        view.configure(this, message);
    }
    public void signedIn(Account account) {
        session.begin(account);
        showDashboard();
    }
    private void showDashboard() {
        if (session.account().isEmpty()) { showAuth(""); return; }
        WorkspaceController view = (WorkspaceController) load("workspace.fxml");
        view.configure(this, session.account().orElseThrow());
    }
    private ViewController load(String file) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/datasage/views/" + file));
            Parent root = loader.load();
            if (controller != null) controller.dispose();
            controller = loader.getController(); stage.getScene().setRoot(root);
            if (!reducedMotion.get()) {
                FadeTransition fade = new FadeTransition(Duration.millis(260), root);
                fade.setFromValue(0); fade.setToValue(1); fade.play();
            }
            return controller;
        } catch (IOException ex) { throw new IllegalStateException("Unable to load the application view", ex); }
    }
    public AuthService auth() { return auth; }
    public ExecutorService worker() { return worker; }
    public BooleanProperty reducedMotionProperty() { return reducedMotion; }
    @Override public void stop() {
        if (controller != null) controller.dispose();
        if (sessionCheck != null) sessionCheck.stop();
        worker.shutdownNow(); session.clear();
    }
    public static void main(String[] args) { launch(args); }
}
