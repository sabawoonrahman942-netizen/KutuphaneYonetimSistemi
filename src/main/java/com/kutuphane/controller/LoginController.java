package com.kutuphane.controller;

import com.kutuphane.MainApplication;
import com.kutuphane.model.User;
import com.kutuphane.repository.UserRepository;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.io.IOException;

public class LoginController {

    @FXML private TextField txtUsername;
    @FXML private PasswordField txtPassword;

    private final UserRepository userRepository = new UserRepository();

    @FXML
    private void handleLogin() {
        String username = txtUsername.getText();
        String password = txtPassword.getText();

        User user = userRepository.authenticate(username, password);

        if (user != null) {
            if ("ADMIN".equals(user.getRole()) && "pass123".equals(password)) {
                txtPassword.clear();
                if (!changeInitialPassword(user)) return;
            }
            showAlert("Başarılı", "Giriş başarılı! Hoş geldiniz, " + user.getFullName(), Alert.AlertType.INFORMATION);
            openMainView(user);
        } else {
            showAlert("Hata", "Kullanıcı adı veya şifre hatalı.", Alert.AlertType.ERROR);
        }
    }

    private boolean changeInitialPassword(User user) {
        var dialog = new javafx.scene.control.Dialog<javafx.scene.control.ButtonType>();
        dialog.setTitle("İlk giriş");
        dialog.setHeaderText("Devam etmek için en az 8 karakterli yeni bir parola belirleyin.");
        var password = new PasswordField();
        var repeat = new PasswordField();
        password.setPromptText("Yeni parola");
        repeat.setPromptText("Yeni parola tekrar");
        var ok = javafx.scene.control.ButtonType.OK;
        var pane = dialog.getDialogPane();
        pane.getButtonTypes().addAll(ok, javafx.scene.control.ButtonType.CANCEL);
        pane.setContent(new javafx.scene.layout.VBox(8, password, repeat));
        pane.lookupButton(ok).disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                () -> password.getText().strip().length() < 8 || !password.getText().equals(repeat.getText()),
                password.textProperty(), repeat.textProperty()));
        if (dialog.showAndWait().orElse(null) != ok) return false;
        user.setPassword(password.getText());
        boolean saved = userRepository.update(user) != null;
        user.setPassword(null);
        if (!saved) showAlert("Hata", "Parola kaydedilemedi.", Alert.AlertType.ERROR);
        return saved;
    }

    private void openMainView(User user) {
        try {
            Stage currentStage = (Stage) txtUsername.getScene().getWindow();

            FXMLLoader loader = new FXMLLoader(MainApplication.class.getResource("main-view.fxml"));
            Scene scene = new Scene(loader.load(), 950, 650);

            MainController mainController = loader.getController();
            mainController.setActiveUser(user); // Kullanıcı bilgisini ve rolünü MainController'a aktar

            currentStage.setScene(scene);
            currentStage.setTitle("Kütüphane Yönetim Sistemi - " + user.getRole());

        } catch (IOException e) {
            e.printStackTrace();
            showAlert("Sistem Hatası", "Ana ekran yüklenirken bir hata oluştu.", Alert.AlertType.ERROR);
        }
    }

    private void showAlert(String title, String content, Alert.AlertType type) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }
}