package com.kutuphane.controller;

import com.kutuphane.model.*;
import com.kutuphane.repository.UserRepository;
import com.kutuphane.repository.UserRepositoryFactory;

import javafx.fxml.FXML;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;

import java.util.Locale;

public class UserController {

    @FXML private TableView<User> userTable;
    @FXML private TableColumn<User, Integer> idColumn;
    @FXML private TableColumn<User, String> usernameColumn;
    @FXML private TableColumn<User, String> fullNameColumn;
    @FXML private TableColumn<User, String> roleColumn;
    @FXML private TableColumn<User, Double> debtColumn;
    @FXML private TableColumn<User, String> phoneColumn;
    @FXML private TableColumn<User, String> emailColumn;

    @FXML private TextField txtUsername, txtFullName, txtSearch;
    @FXML private TextField txtPhone, txtEmail;
    @FXML private PasswordField txtPassword;
    @FXML private ComboBox<String> cmbRole;

    private final UserRepository userRepository = new UserRepository();

    private User actor;

    private final ObservableList<User> userList =
            FXCollections.observableArrayList();

    @FXML
    public void initialize() {


        idColumn.setCellValueFactory(new PropertyValueFactory<>("id"));
        usernameColumn.setCellValueFactory(new PropertyValueFactory<>("username"));
        fullNameColumn.setCellValueFactory(new PropertyValueFactory<>("fullName"));
        roleColumn.setCellValueFactory(new PropertyValueFactory<>("role"));

        // Telefon ve e-posta sütunları
        phoneColumn.setCellValueFactory(new PropertyValueFactory<>("phone"));
        emailColumn.setCellValueFactory(new PropertyValueFactory<>("email"));

        // Üyenin borcunu göster
        debtColumn.setCellValueFactory(data ->
                new SimpleObjectProperty<Double>(
                        data.getValue() instanceof Member member
                                ? member.getDebt() : null
                )
        );

        // Arama sistemi
        FilteredList<User> filteredUsers =
                new FilteredList<>(userList, user -> true);

        txtSearch.textProperty().addListener((obs, old, value) -> {

            String search = normalize(value);
            userTable.getSelectionModel().clearSelection();

            filteredUsers.setPredicate(user ->
                    normalize(user.getFullName()).contains(search)
                            || normalize(user.getUsername()).contains(search)
                            || String.valueOf(user.getId()).contains(search)
            );
        });

        userTable.setItems(filteredUsers);

        // Seçilen kullanıcıyı forma aktar
        userTable.getSelectionModel().selectedItemProperty()
                .addListener((obs, old, user) -> {

                    if (user != null) {
                        txtUsername.setText(user.getUsername());
                        txtFullName.setText(user.getFullName());
                        txtPhone.setText(user.getPhone());
                        txtEmail.setText(user.getEmail());
                        cmbRole.setValue(user.getRole());
                        txtPassword.clear();
                    } else {
                        handleClearForm();
                    }
                });

    }

    private String normalize(String text) {
        return text == null ? "" :
                text.trim().toLowerCase(Locale.forLanguageTag("tr"));
    }

    public void setActor(User user) {
        if (user == null || !user.isStaff()) throw new SecurityException("Personel yetkisi gerekli.");
        actor = user;
        cmbRole.setItems(FXCollections.observableArrayList("UYE"));
        if (actor.canManagePersonnel()) cmbRole.getItems().add("PERSONEL");
        handleClearForm();
        loadUsers();
    }

    private boolean canManage(String role) {
        return actor != null && actor.isStaff() && ("UYE".equals(role)
                || (actor.canManagePersonnel() && "PERSONEL".equals(role)));
    }

    // Kullanıcıları listele
    private void loadUsers() {
        userList.setAll(userRepository.findAll().stream()
                .filter(user -> canManage(user.getRole()))
                .toList());
    }

    // Kullanıcı ekle
    @FXML
    private void handleAddUser() {

        if (!validateFields()) return;

        if (txtPassword.getText().isBlank()) {
            showAlert("Şifre boş bırakılamaz.");
            return;
        }

        if (!canManage(cmbRole.getValue())) {
            showAlert("Bu rolü oluşturma yetkiniz yok.");
            return;
        }

        User user = createUser(0, txtPassword.getText(), 0.0);

        if (userRepository.save(user) != null) {
            handleClearForm();
            loadUsers();
        } else {
            showAlert("Kullanıcı eklenemedi. Kullanıcı adı ve e-posta başka bir hesapta kayıtlı olabilir.");
        }
    }

    // Kullanıcı güncelle
    @FXML
    private void handleUpdateUser() {

        User selected = userTable.getSelectionModel().getSelectedItem();

        if (selected == null) {
            showAlert("Önce bir kullanıcı seçin.");
            return;
        }

        if (!validateFields()) return;

        if (!canManage(selected.getRole()) || !selected.getRole().equals(cmbRole.getValue())) {
            showAlert("Mevcut kullanıcının rolü değiştirilemez.");
            return;
        }

        String password = txtPassword.getText().isBlank()
                ? null : txtPassword.getText();

        double debt = selected instanceof Member member
                ? member.getDebt() : 0.0;

        User updated = createUser(selected.getId(), password, debt);

        if (userRepository.update(updated) != null) {
            handleClearForm();
            loadUsers();
        } else {
            showAlert("Güncelleme başarısız. Kullanıcı adı ve e-posta başka bir hesapta kayıtlı olabilir.");
        }
    }

    // FACTORY TASARIM DESENİ
    private User createUser(int id, String password, double debt) {

        User user = UserRepositoryFactory.createUser(
                id,
                txtUsername.getText().trim(),
                password,
                txtFullName.getText().trim(),
                cmbRole.getValue(),
                debt
        );

        user.setRole(cmbRole.getValue());
        user.setPhone(txtPhone.getText().trim());
        user.setEmail(txtEmail.getText().trim());

        return user;
    }

    // Kullanıcı sil
    @FXML
    private void handleMemberLoans() {
        User selected = userTable.getSelectionModel().getSelectedItem();
        if (!canManage("UYE") || selected == null || !"UYE".equals(selected.getRole())) {
            showAlert("Önce bir üye seçin.");
            return;
        }
        var dialog = new Dialog<Void>();
        dialog.setTitle(selected.getFullName() + " · Ödünç Detayı");
        dialog.getDialogPane().setContent(new MemberView().loans(selected.getId()));
        dialog.getDialogPane().setPrefSize(780, 480);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.showAndWait();
    }

    @FXML
    private void handleDeleteUser() {

        User selected = userTable.getSelectionModel().getSelectedItem();

        if (selected == null) {
            showAlert("Önce bir kullanıcı seçin.");
            return;
        }

        if (!canManage(selected.getRole())
                || "admin".equalsIgnoreCase(selected.getUsername())) {
            showAlert("Yönetici hesabı silinemez.");
            return;
        }

        Alert confirm = new Alert(
                Alert.AlertType.CONFIRMATION,
                selected.getFullName() + " silinsin mi?",
                ButtonType.YES, ButtonType.NO
        );

        if (confirm.showAndWait().orElse(ButtonType.NO) == ButtonType.YES) {
            try {
                userRepository.delete(selected.getId());
            } catch (IllegalArgumentException e) {
                showAlert(e.getMessage());
                return;
            }
            handleClearForm();
            loadUsers();
        }
    }

    // Formu temizle
    @FXML
    private void handleClearForm() {

        txtUsername.clear();
        txtFullName.clear();
        txtPassword.clear();
        txtPhone.clear();
        txtEmail.clear();

        cmbRole.getSelectionModel().clearSelection();
        cmbRole.setValue(null);
        userTable.getSelectionModel().clearSelection();
    }

    // Bilgilerin doğruluğunu kontrol et
    private boolean validateFields() {

        if (txtUsername.getText().isBlank()
                || txtFullName.getText().isBlank()
                || cmbRole.getValue() == null) {

            showAlert("Zorunlu alanları doldurun.");
            return false;
        }

        String phone = txtPhone.getText().trim();
        String email = txtEmail.getText().trim();

        if (!phone.isEmpty() && !phone.matches("\\+?[0-9]{10,15}")) {
            showAlert("Geçerli bir telefon numarası girin.");
            return false;
        }

        if (!email.isEmpty()
                && !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {

            showAlert("Geçerli bir e-posta adresi girin.");
            return false;
        }

        return true;
    }

    private void showAlert(String message) {

        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("Uyarı");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}