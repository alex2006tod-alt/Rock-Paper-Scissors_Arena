module ro.mpp.exam {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.logging;
    requires java.net.http;
    requires com.fasterxml.jackson.databind;

    opens ro.mpp.exam to javafx.fxml, com.fasterxml.jackson.databind;
    exports ro.mpp.exam;
}
