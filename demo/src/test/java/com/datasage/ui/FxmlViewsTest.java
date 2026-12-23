package com.datasage.ui;

import java.util.concurrent.*;
import java.nio.file.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.*;
import javafx.scene.control.*;
import com.datasage.Main;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named="datasage.ui.tests", matches="true")
class FxmlViewsTest {
    @BeforeAll static void toolkit() throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        Platform.startup(() -> { Platform.setImplicitExit(false); ready.countDown(); });
        assertTrue(ready.await(10,TimeUnit.SECONDS));
    }
    static <T> T fx(Callable<T> work) throws Exception {
        FutureTask<T> task=new FutureTask<>(work); Platform.runLater(task); return task.get(15,TimeUnit.SECONDS);
    }
    @Test void loadsBothFxmlViewsAndSwitchesSignupFields() throws Exception {
        fx(() -> {
            FXMLLoader loader=new FXMLLoader(getClass().getResource("/com/datasage/views/auth.fxml"));
            Parent root=loader.load(); Stage stage=new Stage(); Scene scene=new Scene(root,1260,860);
            scene.getStylesheets().add(getClass().getResource("/com/datasage/theme.css").toExternalForm());
            stage.setScene(scene); stage.show(); root.applyCss(); root.layout();
            assertNotNull(root.lookup("#googleSignIn"));
            assertNull(root.lookup("#githubSignIn"));
            assertFalse(root.lookup("#cancelOAuth").isManaged());
            assertFalse(root.lookup("#usernameGroup").isManaged());
            snapshot(root,"signin");
            ((ToggleButton)root.lookup("#signUpTab")).fire(); root.applyCss(); root.layout();
            assertTrue(root.lookup("#usernameGroup").isManaged()); assertTrue(root.lookup("#confirmationGroup").isVisible());
            snapshot(root,"signup");
            ((com.datasage.controller.ViewController)loader.getController()).dispose();
            FXMLLoader dashboard=new FXMLLoader(getClass().getResource("/com/datasage/views/dashboard.fxml"));
            Parent next=dashboard.load(); scene.setRoot(next); next.applyCss(); next.layout();
            assertEquals(3,((TableView<?>)next.lookup("#datasetTable")).getItems().size());
            ((TextField)next.lookup("#search")).setText("traffic");
            assertEquals(1,((TableView<?>)next.lookup("#datasetTable")).getItems().size());
            ((TextField)next.lookup("#search")).clear();
            snapshot(next,"dashboard");
            ((com.datasage.controller.ViewController)dashboard.getController()).dispose(); stage.close(); return null;
        });
    }
    @Test void signupSignInAndSignOutThroughTheRealDatabase() throws Exception {
        Assumptions.assumeTrue("true".equals(System.getenv("DATASAGE_TEST_DB")));
        assertTrue(System.getenv().getOrDefault("DB_NAME", "").startsWith("datasage_test"));
        String name = "ui_" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0,12);
        String email = name + "@example.com", password = "a unique UI test passphrase";
        Main app = new Main();
        Stage stage = fx(() -> { Stage window = new Stage(); app.start(window); app.reducedMotionProperty().set(true); return window; });
        try {
            fx(() -> {
                Parent root = stage.getScene().getRoot();
                ((ToggleButton)root.lookup("#signUpTab")).fire();
                ((TextField)root.lookup("#username")).setText(name);
                ((TextField)root.lookup("#email")).setText(email);
                ((PasswordField)root.lookup("#password")).setText(password);
                ((PasswordField)root.lookup("#confirmation")).setText(password);
                ((Button)root.lookup("#submit")).fire(); return null;
            });
            await(() -> ((Label)stage.getScene().getRoot().lookup("#message")).getText().startsWith("Account created"));
            fx(() -> {
                Parent root = stage.getScene().getRoot();
                ((PasswordField)root.lookup("#password")).setText("wrong password");
                ((Button)root.lookup("#submit")).fire(); return null;
            });
            await(() -> ((Label)stage.getScene().getRoot().lookup("#message")).getText().startsWith("Unable to sign in"));
            fx(() -> {
                Parent root = stage.getScene().getRoot();
                ((PasswordField)root.lookup("#password")).setText(password);
                ((Button)root.lookup("#submit")).fire(); return null;
            });
            await(() -> stage.getScene().getRoot().lookup("#sidebarName") != null);
            fx(() -> {
                Parent root = stage.getScene().getRoot();
                assertEquals(name, ((Label)root.lookup("#sidebarName")).getText());
                root.applyCss(); root.layout(); snapshot(root,"signed-in");
                ((Button)root.lookupAll(".button").stream().filter(node -> ((Button)node).getText().contains("Sign out")).findFirst().orElseThrow()).fire();
                stage.getScene().getRoot().applyCss(); stage.getScene().getRoot().layout();
                assertNotNull(stage.getScene().getRoot().lookup("#email"));
                assertEquals("",((PasswordField)stage.getScene().getRoot().lookup("#password")).getText());
                return null;
            });
        } finally { fx(() -> { app.stop(); stage.close(); return null; }); }
    }
    @Test void workspaceImportsDemoProfilesAndRendersLocalECharts() throws Exception {
        Main app = new Main();
        Stage stage = fx(() -> {
            Stage window = new Stage(); app.start(window); app.reducedMotionProperty().set(true);
            app.signedIn(new com.datasage.auth.Account(1, "workspace_test", "workspace@example.com"));
            return window;
        });
        try {
            fx(() -> {
                Parent root = stage.getScene().getRoot(); root.applyCss(); root.layout(); snapshot(root, "studio-welcome");
                ((Button)root.lookup("#demoButton")).fire(); return null;
            });
            await(() -> ((TableView<?>)stage.getScene().getRoot().lookup("#preview")).getItems().size() == 12);
            fx(() -> {
                Parent root = stage.getScene().getRoot();
                root.applyCss(); root.layout(); snapshot(root, "analytics-workspace");
                ((Button)root.lookupAll(".button").stream().filter(n -> ((Button)n).getText().equals("Dashboards")).findFirst().orElseThrow()).fire();
                return null;
            });
            await(() -> {
                var cards = (javafx.scene.layout.TilePane)stage.getScene().getRoot().lookup("#chartCards");
                int ready = 0;
                for (var card : cards.getChildren()) if (card instanceof javafx.scene.layout.VBox box)
                    for (var node : box.getChildren()) if (node instanceof javafx.scene.web.WebView web) {
                        try {
                            if (Boolean.TRUE.equals(web.getEngine().executeScript("window.chartReady === true && chart.getOption().series[0].data.length > 0"))) ready++;
                        } catch (Exception ignored) { return false; }
                    }
                return ready >= 4 && ready == cards.getChildren().size();
            });
            fx(() -> {
                Parent root = stage.getScene().getRoot();
                assertEquals(6, ((TableView<?>)root.lookup("#statistics")).getItems().size());
                assertFalse(((Button)root.lookup("#sendButton")).isDisabled());
                assertTrue(((Label)root.lookup("#datasetInfo")).getText().contains("12 rows"));
                assertTrue(((javafx.scene.layout.TilePane)root.lookup("#chartCards")).getChildren().size() >= 4);
                root.applyCss(); root.layout(); snapshot(root, "analytics-workspace");
                ((Button)root.lookupAll(".button").stream().filter(n -> ((Button)n).getText().equals("Dashboards")).findFirst().orElseThrow()).fire();
                return null;
            });
            // WebView composites SVG text on a later pulse than its JavaScript completion event.
            Thread.sleep(350);
            fx(() -> {
                Parent root = stage.getScene().getRoot(); root.applyCss(); root.layout();
                var cards = (javafx.scene.layout.TilePane)root.lookup("#chartCards");
                assertEquals(cards.getChildren().get(0).getLayoutY(), cards.getChildren().get(1).getLayoutY(), 1.0);
                snapshot(root, "studio-dashboard"); return null;
            });
        } catch (AssertionError failure) {
            fx(() -> {
                var cards = (javafx.scene.layout.TilePane)stage.getScene().getRoot().lookup("#chartCards");
                for (var card : cards.getChildren()) if (card instanceof javafx.scene.layout.VBox box)
                    for (var node : box.getChildren()) if (node instanceof javafx.scene.web.WebView web) {
                        System.out.println("Chart diagnostic: " + web.getEngine().getLoadWorker().getState() + " "
                            + web.getEngine().executeScript("JSON.stringify({ready:window.chartReady,type:typeof chart,series:typeof chart==='undefined'||!chart.getOption()?null:chart.getOption().series,calls:window.renderCalls,error:window.renderError,body:document.body.innerText.substring(0,80),paths:document.querySelectorAll('canvas').length,width:window.innerWidth,height:window.innerHeight})"));
                    }
                snapshot(stage.getScene().getRoot(), "studio-diagnostic"); return null;
            });
            throw failure;
        } finally { fx(() -> { app.stop(); stage.close(); return null; }); }
    }
    @Test void csvImportAutomaticallyRunsOperationsRendersReportAndSwitchesContext() throws Exception {
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var seen = java.util.concurrent.ConcurrentHashMap.<String>newKeySet();
        com.datasage.ai.LLMClient model = (system, prompt, name, schema) -> {
            try {
                var input = json.readTree(prompt); calls.incrementAndGet();
                String datasetId = input.path("dataset_id").asText(); seen.add(datasetId);
                boolean reviews = input.path("schema").toString().contains("rating");
                String opId = "computed_" + calls.get();
                boolean completed = input.path("execution_feedback").asText().startsWith("Requested operations completed");
                var response = json.createObjectNode().put("phase", completed ? "FINAL_REPORT" : "ANALYSIS_PLAN")
                    .put("dataset_id", datasetId).put("message", "Ready");
                for (String field : java.util.List.of("requested_operations", "cleaning_plan", "charts", "report", "warnings", "suggested_questions")) response.putArray(field);
                if (!completed) {
                    var plan = new com.datasage.model.AnalysisPlan("chart", "Comparison", "bar", reviews ? "product" : "region",
                        reviews ? "rating" : "revenue", "AVG", "NONE", java.util.List.of(), "ASC", 30);
                    response.withArray("requested_operations").addObject().put("operation_id", opId).put("kind", "ANALYZE").set("plan", json.valueToTree(plan));
                } else {
                    var entries = input.path("previous_results"); String source = entries.get(entries.size()-1).path("operation_id").asText();
                    for (String title : com.datasage.ai.AnalysisWorkflow.SECTIONS) {
                        var section = response.withArray("report").addObject().put("title", title)
                            .put("text", "The working dataset has {{f0}} observations. The selected comparison uses locally calculated values; unknown sampling conditions limit generalization.");
                        section.putArray("evidence_ids").add("f0");
                    }
                    var chart = response.withArray("charts").addObject().put("chart_id", "comparison").put("operation_id", source)
                        .put("title", reviews ? "Ratings by product" : "Revenue by region").put("purpose", "Compare group means.")
                        .put("interpretation", "The chart presents the computed group means for the imported sample.")
                        .put("limitations", "No causal interpretation is supported.");
                    chart.putArray("evidence_ids").add("f0");
                }
                return CompletableFuture.completedFuture(response);
            } catch (Exception ex) { return CompletableFuture.failedFuture(ex); }
        };
        var controller = new com.datasage.controller.WorkspaceController(model);
        Stage stage = fx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/datasage/views/workspace.fxml"));
            loader.setControllerFactory(type -> controller);
            Parent root = loader.load(); Stage window = new Stage(); window.setScene(new Scene(root,1260,860)); window.show(); return window;
        });
        Path sales = Files.createTempFile("datasage-ui-sales", ".csv"), reviews = Files.createTempFile("datasage-ui-reviews", ".csv");
        Files.writeString(sales, "region,revenue\nEast,10\nWest,30\nEast,20\n");
        Files.writeString(reviews, "product,rating\nAlpha,2\nBeta,4\nAlpha,3\n");
        try {
            fx(() -> { controller.importPath(sales); return null; });
            await(() -> ((Label)stage.getScene().getRoot().lookup("#status")).getText().startsWith("Analysis complete"));
            fx(() -> {
                var root = stage.getScene().getRoot();
                var report = (javafx.scene.layout.VBox)root.lookup("#narrativeBox");
                assertTrue(report.getChildren().stream().anyMatch(n -> n instanceof Label l && l.getText().equals("Executive summary")));
                assertTrue(report.getChildren().stream().anyMatch(n -> n instanceof Label l && l.getText().equals("Conclusion")));
                assertEquals(1,((javafx.scene.layout.TilePane)root.lookup("#chartCards")).getChildren().size());
                controller.importPath(reviews); return null;
            });
            await(() -> seen.size()==2 && ((Label)stage.getScene().getRoot().lookup("#status")).getText().startsWith("Analysis complete"));
            await(() -> {
                var cards=(javafx.scene.layout.TilePane)stage.getScene().getRoot().lookup("#chartCards");
                var box=(javafx.scene.layout.VBox)cards.getChildren().getFirst();
                for (var child : box.getChildren()) if(child instanceof javafx.scene.web.WebView web)
                    try { return Boolean.TRUE.equals(web.getEngine().executeScript("window.chartReady === true && chart.getOption().series[0].data.length === 2")); }
                    catch (Exception ignored) { return false; }
                return false;
            });
            fx(() -> {
                var root=stage.getScene().getRoot();
                assertEquals("product",((TableView<?>)root.lookup("#preview")).getColumns().getFirst().getText());
                ((TextArea)root.lookup("#question")).setText("Which product has the lowest rating?");
                ((Button)root.lookup("#sendButton")).fire(); return null;
            });
            await(() -> calls.get()>=6 && !stage.getScene().getRoot().lookup("#busy").isVisible());
            fx(() -> {
                var root=stage.getScene().getRoot();
                assertTrue(((javafx.scene.layout.VBox)root.lookup("#messages")).getChildren().stream().noneMatch(n -> n instanceof Label l && l.getText().contains("requested_operations")));
                ((ComboBox<?>)root.lookup("#datasetPicker")).getSelectionModel().select(0);
                assertEquals("region",((TableView<?>)root.lookup("#preview")).getColumns().getFirst().getText());
                return null;
            });
        } finally {
            fx(() -> { controller.dispose(); stage.close(); return null; }); Files.deleteIfExists(sales); Files.deleteIfExists(reviews);
        }
    }
    private static void await(Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) { if (fx(condition)) return; Thread.sleep(50); }
        fail("UI action did not complete within 20 seconds");
    }
    static void snapshot(Parent root,String name) throws Exception {
        WritableImage image=root.snapshot(null,null);
        BufferedImage output=new BufferedImage((int)image.getWidth(),(int)image.getHeight(),BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<output.getHeight();y++) for(int x=0;x<output.getWidth();x++) output.setRGB(x,y,image.getPixelReader().getArgb(x,y));
        Path folder=Path.of("target","ui-previews"); Files.createDirectories(folder);
        ImageIO.write(output,"png",folder.resolve(name+".png").toFile());
    }
}
