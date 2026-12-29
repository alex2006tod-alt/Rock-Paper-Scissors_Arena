package ro.mpp.exam;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import java.io.IOException;
import java.util.Objects;

public class Main extends Application {

    private GameController controller;

    @Override
    public void start(Stage stage) throws IOException {
        ClientConfig config = ClientConfig.load(getParameters().getRaw());

        FXMLLoader fxmlLoader = new FXMLLoader(Main.class.getResource("game.fxml"));
        Parent root = fxmlLoader.load();
        controller = fxmlLoader.getController();
        controller.applyConfigAndConnect(config);

        Scene scene = new Scene(root, 960, 680);
        scene.getStylesheets().add(
                Objects.requireNonNull(Main.class.getResource("style.css")).toExternalForm());

        stage.setScene(scene);
        stage.setTitle("Rock Paper Scissors");
        stage.setMinWidth(820);
        stage.setMinHeight(580);
        stage.show();
    }

    @Override
    public void stop() {
        if (controller != null) {
            controller.shutdown();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
