package com.kutuphane.controller;

import com.kutuphane.model.User;
import com.kutuphane.repository.UserRepository;
import com.kutuphane.repository.UserRepositoryFactory;
import javafx.fxml.FXML;
import javafx.scene.control.*;

public class ProfileController {

    @FXML private Label lblUsername;
    @FXML private TextField txtFullName;
    @FXML private TextField txtPhone;
    @FXML private TextField txtEmail;
    @FXML private PasswordField txtNewPassword;
    @FXML private PasswordField txtConfirmPassword;

    private final UserRepository userRepository = new UserRepository();
    private User currentUser;

    // Kullanıcı bilgilerini ekrana getir
    public void initializeProfile(User user) {

        currentUser = user;

        lblUsername.setText("Kullanıcı Adı: "
                + user.getUsername() + " (" + user.getRole() + ")");

        txtFullName.setText(user.getFullName());
        txtPhone.setText(user.getPhone());
        txtEmail.setText(user.getEmail());
    }

    // Profil bilgilerini kaydet
    @FXML
    private void handleSaveProfile() {

        if (currentUser == null) return;

        String name = txtFullName.getText().trim();
        String phone = txtPhone.getText().trim();
        String email = txtEmail.getText().trim();
        String password = txtNewPassword.getText();
        String confirm = txtConfirmPassword.getText();

        if (name.isBlank()) {
            showAlert("Ad soyad boş bırakılamaz.");
            return;
        }

        if (!phone.isEmpty() && !phone.matches("\\+?[0-9]{10,15}")) {
            showAlert("Geçerli bir telefon numarası girin.");
            return;
        }

        if (!email.isEmpty()
                && !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
            showAlert("Geçerli bir e-posta adresi girin.");
            return;
        }

        if (!password.equals(confirm)) {
            showAlert("Şifreler eşleşmiyor.");
            return;
        }

        if (password.isEmpty()) {
            password = null;
        }

        User updated = UserRepositoryFactory.createUser(
                currentUser.getId(),
                currentUser.getUsername(),
                password,
                name,
                currentUser.getRole(),
                0
        );

        updated.setRole(currentUser.getRole());
        updated.setPhone(phone);
        updated.setEmail(email);

        if (userRepository.update(updated) != null) {

            currentUser.setFullName(name);
            currentUser.setPhone(phone);
            currentUser.setEmail(email);

            txtNewPassword.clear();
            txtConfirmPassword.clear();

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Başarılı");
            alert.setHeaderText(null);
            alert.setContentText("Profiliniz güncellendi.");
            alert.showAndWait();

        } else {
            showAlert("Profil güncellenemedi. E-posta başka bir hesapta kayıtlı olabilir.");
        }
    }

    private void showAlert(String message) {

        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("Uyarı");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}