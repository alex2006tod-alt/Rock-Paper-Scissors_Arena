module ro.mpp.exam {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.logging;
    requires java.net.http;

    opens ro.mpp.exam to javafx.fxml;
    exports ro.mpp.exam;
}