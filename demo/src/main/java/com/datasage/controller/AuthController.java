package com.datasage.controller;

import com.datasage.Main;
import com.datasage.auth.*;
import com.datasage.ui.DataField;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.Arrays;

public final class AuthController implements ViewController {
    @FXML private TextField email, username;
    @FXML private PasswordField password, confirmation;
    @FXML private VBox usernameGroup, confirmationGroup;
    @FXML private Label title, subtitle, message, passwordHint, switchPrompt;
    @FXML private Button submit, switchMode, googleSignIn, cancelOAuth;
    @FXML private ToggleButton signInTab, signUpTab;
    @FXML private CheckBox reducedMotion;
    @FXML private ProgressIndicator busy;
    @FXML private DataField dataField;
    private Main app;
    private Task<Account> oauthTask;
    private boolean signingUp, disposed;
    @FXML private void initialize() {
        setMode(false);
        limit(email, 254); limit(username, 40); limit(password, 128); limit(confirmation, 128);
    }
    private void limit(TextField field, int max) {
        field.setTextFormatter(new TextFormatter<String>(change -> change.getControlNewText().length() <= max ? change : null));
    }
    public void configure(Main app, String notice) {
        this.app = app;
        reducedMotion.selectedProperty().bindBidirectional(app.reducedMotionProperty());
        dataField.reducedMotionProperty().bind(app.reducedMotionProperty());
        message.setText(notice);
    }
    @FXML private void showSignIn() { setMode(false); }
    @FXML private void showSignUp() { setMode(true); }
    @FXML private void toggleMode() { setMode(!signingUp); }
    private void setMode(boolean signup) {
        signingUp = signup; signInTab.setSelected(!signup); signUpTab.setSelected(signup);
        usernameGroup.setVisible(signup); usernameGroup.setManaged(signup);
        confirmationGroup.setVisible(signup); confirmationGroup.setManaged(signup);
        title.setText(signup ? "Make room for insight." : "Good to see you again.");
        subtitle.setText(signup ? "Create your account. Start seeing the bigger picture." : "Sign in to your own DataSage workspace.");
        submit.setText(signup ? "Create account  →" : "Sign in  →");
        switchPrompt.setText(signup ? "Already have an account?" : "New to DataSage?");
        switchMode.setText(signup ? "Sign in" : "Create an account");
        passwordHint.setVisible(signup); passwordHint.setManaged(signup);
        password.clear(); confirmation.clear(); message.setText(""); message.getStyleClass().remove("success");
    }
    @FXML private void submit() {
        if (submit.isDisabled() || disposed) return;
        if (email.getText().isBlank() || password.getText().isEmpty() || (signingUp && (username.getText().isBlank() || confirmation.getText().isEmpty()))) {
            message.setText("Please complete all fields to continue."); return;
        }
        String address = email.getText(), name = username.getText();
        char[] secret = password.getText().toCharArray(), repeated = confirmation.getText().toCharArray();
        boolean signup = signingUp;
        password.clear(); confirmation.clear(); setBusy(true); message.setText("");
        Task<Account> task = new Task<>() {
            @Override protected Account call() throws AuthException {
                try {
                    if (signup) { app.auth().signUp(name, address, secret, repeated); return null; }
                    return app.auth().signIn(address, secret);
                } finally { Arrays.fill(secret, '\0'); Arrays.fill(repeated, '\0'); }
            }
        };
        task.setOnSucceeded(event -> {
            if (disposed) return;
            setBusy(false);
            if (signup) {
                setMode(false); username.clear();
                message.getStyleClass().add("success"); message.setText("Account created. Sign in with your new password."); password.requestFocus();
            } else app.signedIn(task.getValue());
        });
        task.setOnFailed(event -> {
            if (disposed) return;
            setBusy(false); message.getStyleClass().remove("success");
            message.setText(task.getException() instanceof AuthException ? task.getException().getMessage() : "Something went wrong. Please try again.");
        });
        app.worker().execute(task);
    }
    @FXML private void googleSignIn() { providerSignIn("google"); }
    @FXML private void cancelOAuth() {
        if (oauthTask != null) oauthTask.cancel(true);
    }
    private void providerSignIn(String provider) {
        if (disposed || submit.isDisabled()) return;
        password.clear(); confirmation.clear(); setBusy(true);
        message.getStyleClass().remove("success");
        message.setText("Complete sign-in in your browser. This window will update when you return.");
        cancelOAuth.setVisible(true); cancelOAuth.setManaged(true);
        Task<Account> task = new Task<>() {
            @Override protected Account call() throws AuthException {
                return new OAuthSignIn().signIn(provider, url -> {
                    java.util.concurrent.FutureTask<Void> open = new java.util.concurrent.FutureTask<>(() -> {
                        if (!isCancelled() && !disposed) app.getHostServices().showDocument(url);
                        return null;
                    });
                    javafx.application.Platform.runLater(open);
                    try { open.get(10, java.util.concurrent.TimeUnit.SECONDS); }
                    catch (Exception ex) { throw new IllegalStateException("Unable to open browser"); }
                });
            }
        };
        oauthTask = task;
        task.setOnSucceeded(event -> { if (!disposed) { finishOAuth(); app.signedIn(task.getValue()); } });
        task.setOnFailed(event -> {
            if (!disposed) {
                finishOAuth();
                message.setText(task.getException() instanceof AuthException ? task.getException().getMessage() : "Sign-in failed. Please try again.");
            }
        });
        task.setOnCancelled(event -> { if (!disposed) { finishOAuth(); message.setText("Sign-in cancelled."); } });
        app.worker().execute(task);
    }
    private void finishOAuth() {
        oauthTask = null; setBusy(false); cancelOAuth.setVisible(false); cancelOAuth.setManaged(false);
    }
    private void setBusy(boolean value) {
        googleSignIn.setDisable(value);
        submit.setDisable(value); switchMode.setDisable(value); signInTab.setDisable(value); signUpTab.setDisable(value);
        email.setDisable(value); username.setDisable(value); password.setDisable(value); confirmation.setDisable(value);
        busy.setVisible(value); busy.setManaged(value);
        submit.setText(value ? "Please wait…" : signingUp ? "Create account  →" : "Sign in  →");
    }
    @Override public void dispose() {
        disposed = true; if (oauthTask != null) oauthTask.cancel(true); password.clear(); confirmation.clear(); dataField.stop();
        if (app != null) reducedMotion.selectedProperty().unbindBidirectional(app.reducedMotionProperty());
    }
}
