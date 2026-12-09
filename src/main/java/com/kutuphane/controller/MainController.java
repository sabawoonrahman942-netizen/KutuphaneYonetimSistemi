package com.kutuphane.controller;

import com.kutuphane.MainApplication;
import com.kutuphane.db.DatabaseManager;
import com.kutuphane.model.User;
import com.kutuphane.repository.CirculationFacade;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.VBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.Priority;
import javafx.stage.Stage;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class MainController {

    @FXML private AnchorPane contentArea;
    @FXML private Label lblUserInfo;

    @FXML private Button btnUsers;
    @FXML private Button btnBooks;
    @FXML private Button btnLoans;
    @FXML private Button btnCirculation;
    @FXML private Button btnProfile;

    private User activeUser = null;

    // ==========================================
    // UYGULAMA BASLANGICI
    // ==========================================

    @FXML
    public void initialize() {
        applyAuthorization(null);
        handleWelcome();
    }

    public void setActiveUser(User user) {

        this.activeUser = user;

        if (user != null) {

            lblUserInfo.setText(
                    "Giriş Yapan: " +
                            user.getFullName() +
                            " (" + user.getRole() + ")"
            );

            applyAuthorization(user.getRole());
            handleWelcome();

        } else {

            lblUserInfo.setText("Giriş Yapılmadı");
            applyAuthorization(null);
            contentArea.getChildren().clear();
        }
    }

    // ==========================================
    // KULLANICI YETKILENDIRME
    // ==========================================

    private boolean isMember() {
        return activeUser != null && "UYE".equals(activeUser.getRole());
    }

    private boolean isPersonnel() {

        return activeUser != null &&
                ("ADMIN".equals(activeUser.getRole()) ||
                        "PERSONEL".equals(activeUser.getRole()));
    }

    private void applyAuthorization(String role) {

        boolean isAdminOrPersonnel =
                "ADMIN".equals(role) ||
                        "PERSONEL".equals(role);

        boolean isLoggedIn = role != null;

        btnUsers.setDisable(!isAdminOrPersonnel);
        btnBooks.setDisable(!isAdminOrPersonnel && !isMember());
        btnLoans.setDisable(!isAdminOrPersonnel && !isMember());
        btnBooks.setText(isMember() ? "Kitap Kataloğu" : "Kitaplar");
        btnLoans.setText(isMember() ? "Ödünçlerim" : "Ödünç İşlemleri");
        btnCirculation.setDisable(!isAdminOrPersonnel && !isMember());
        btnCirculation.setText(isMember() ? "Rezervasyonlarım" : "Envanter ve Ayarlar");
        btnProfile.setDisable(!isLoggedIn);
    }

    // ==========================================
    // ANA SAYFA TASARIMI
    // ==========================================

    @FXML
    private void handleWelcome() {

        contentArea.getChildren().clear();

        if (activeUser == null) {
            return;
        }

        VBox dashboard = new VBox(20);

        dashboard.setPadding(new Insets(20));

        dashboard.setStyle(
                "-fx-background-color: #f1f5f9;"
        );

        // Karsilama paneli

        VBox welcomePanel = new VBox(10);

        welcomePanel.setPadding(new Insets(22));

        welcomePanel.setStyle(
                "-fx-background-color: #102c3c;" +
                        "-fx-background-radius: 12;"
        );

        Label title = new Label("GENEL BAKIŞ");

        title.setStyle(
                "-fx-text-fill: #e6c38a;" +
                        "-fx-font-size: 13px;"
        );

        Label welcome = new Label(
                "Hoş geldiniz, " +
                        activeUser.getFullName() + "!"
        );

        welcome.setWrapText(true);

        welcome.setStyle(
                "-fx-font-size: 25px;" +
                        "-fx-font-weight: bold;" +
                        "-fx-text-fill: white;"
        );

        Label description = new Label(
                isPersonnel()
                        ? "Kütüphanenizi tek bir ekrandan yönetin."
                        : "Kütüphane üye paneline hoş geldiniz."
        );

        description.setWrapText(true);

        description.setStyle(
                "-fx-text-fill: #cbd5e1;" +
                        "-fx-font-size: 14px;"
        );

        welcomePanel.getChildren().addAll(
                title,
                welcome,
                description
        );

        dashboard.getChildren().add(welcomePanel);

        // Personel istatistikleri

        if (isPersonnel()) {

            String totalBooks = getCount(
                    "SELECT COUNT(*) FROM Books"
            );

            String totalMembers = getCount(
                    "SELECT COUNT(*) FROM Users " +
                            "WHERE role = 'UYE'"
            );

            String activeLoans = getCount(
                    "SELECT COUNT(*) FROM Loans " +
                            "WHERE return_date IS NULL"
            );

            String overdueLoans = getCount(
                    "SELECT COUNT(*) FROM Loans " +
                            "WHERE return_date IS NULL " +
                            "AND date(due_date) < date('now', 'localtime')"
            );

            // Istatistik kartlari

            GridPane statistics = new GridPane();

            statistics.setHgap(15);
            statistics.setVgap(15);

            ColumnConstraints column1 =
                    new ColumnConstraints();

            column1.setPercentWidth(50);
            column1.setHgrow(Priority.ALWAYS);

            ColumnConstraints column2 =
                    new ColumnConstraints();

            column2.setPercentWidth(50);
            column2.setHgrow(Priority.ALWAYS);

            statistics.getColumnConstraints().addAll(
                    column1,
                    column2
            );

            statistics.add(
                    createStatCard(
                            "Toplam Kitap",
                            totalBooks,
                            "#2563eb"
                    ),
                    0, 0
            );

            statistics.add(
                    createStatCard(
                            "Toplam Üye",
                            totalMembers,
                            "#16836d"
                    ),
                    1, 0
            );

            statistics.add(
                    createStatCard(
                            "Ödünçteki Kitaplar",
                            activeLoans,
                            "#b7791f"
                    ),
                    0, 1
            );

            statistics.add(
                    createStatCard(
                            "Geciken Kitaplar",
                            overdueLoans,
                            "#dc4444"
                    ),
                    1, 1
            );

            // Hizli islemler

            VBox quickPanel = new VBox(15);

            quickPanel.setPadding(new Insets(18));

            quickPanel.setStyle(
                    "-fx-background-color: white;" +
                            "-fx-background-radius: 12;"
            );

            Label quickTitle =
                    new Label("Hızlı İşlemler");

            quickTitle.setStyle(
                    "-fx-font-size: 18px;" +
                            "-fx-font-weight: bold;" +
                            "-fx-text-fill: #102c3c;"
            );

            HBox quickButtons = new HBox(10);

            quickButtons.getChildren().addAll(

                    createQuickButton(
                            "Kitap Yönetimi",
                            this::handleBookManagement
                    ),

                    createQuickButton(
                            "Üye Yönetimi",
                            this::handleUserManagement
                    ),

                    createQuickButton(
                            "Ödünç İşlemleri",
                            this::handleLoanManagement
                    )
            );

            quickPanel.getChildren().addAll(
                    quickTitle,
                    quickButtons
            );

            dashboard.getChildren().addAll(
                    statistics,
                    quickPanel
            );
        }

        // Kaydirilabilir ekran

        ScrollPane scrollPane =
                new ScrollPane(dashboard);

        scrollPane.setFitToWidth(true);

        scrollPane.setHbarPolicy(
                ScrollPane.ScrollBarPolicy.NEVER
        );

        scrollPane.setStyle(
                "-fx-background-color: transparent;" +
                        "-fx-background: #f1f5f9;"
        );

        contentArea.getChildren().add(scrollPane);

        AnchorPane.setTopAnchor(scrollPane, 0.0);
        AnchorPane.setBottomAnchor(scrollPane, 0.0);
        AnchorPane.setLeftAnchor(scrollPane, 0.0);
        AnchorPane.setRightAnchor(scrollPane, 0.0);
    }

    // ==========================================
    // ISTATISTIK KARTI OLUSTURMA
    // ==========================================

    private VBox createStatCard(
            String title,
            String value,
            String color) {

        VBox card = new VBox(12);

        card.setPadding(new Insets(20));

        card.setMinHeight(120);

        card.setMaxWidth(Double.MAX_VALUE);

        card.setStyle(
                "-fx-background-color: white;" +
                        "-fx-background-radius: 10;" +
                        "-fx-border-color: " + color + ";" +
                        "-fx-border-width: 0 0 0 4;" +
                        "-fx-border-radius: 10;" +
                        "-fx-effect: dropshadow(gaussian, " +
                        "#00000012, 10, 0, 0, 3);"
        );

        Label titleLabel = new Label(title);

        titleLabel.setWrapText(true);

        titleLabel.setStyle(
                "-fx-font-size: 14px;" +
                        "-fx-text-fill: #64748b;"
        );

        Label valueLabel = new Label(value);

        valueLabel.setStyle(
                "-fx-font-size: 34px;" +
                        "-fx-font-weight: bold;" +
                        "-fx-text-fill: " + color + ";"
        );

        card.getChildren().addAll(
                titleLabel,
                valueLabel
        );

        return card;
    }

    // ==========================================
    // VERITABANINDAN ISTATISTIK ALMA
    // ==========================================

    private String getCount(String sql) {

        try (
                Connection connection =
                        DatabaseManager
                                .getInstance()
                                .getConnection();

                PreparedStatement statement =
                        connection.prepareStatement(sql);

                ResultSet resultSet =
                        statement.executeQuery()
        ) {

            if (resultSet.next()) {

                return String.valueOf(
                        resultSet.getInt(1)
                );
            }

        } catch (SQLException e) {

            e.printStackTrace();
        }

        return "—";
    }

    // ==========================================
    // HIZLI ISLEM BUTONLARI
    // ==========================================

    private Button createQuickButton(
            String text,
            Runnable action) {

        Button button = new Button(text);

        button.setPrefHeight(45);

        button.setMaxWidth(Double.MAX_VALUE);

        button.setWrapText(true);

        HBox.setHgrow(
                button,
                Priority.ALWAYS
        );

        button.setStyle(
                "-fx-background-color: #eaf0f4;" +
                        "-fx-text-fill: #102c3c;" +
                        "-fx-font-weight: bold;" +
                        "-fx-background-radius: 7;" +
                        "-fx-cursor: hand;"
        );

        button.setOnAction(
                event -> action.run()
        );

        return button;
    }

    // ==========================================
    // KITAP YONETIMI
    // ==========================================

    @FXML
    private void handleBookManagement() {

        if (isPersonnel()) {

            loadView("book-management-view.fxml");
        } else if (isMember()) {
            showContent(new MemberView().catalog(activeUser));
        }
    }

    // ==========================================
    // UYE YONETIMI
    // ==========================================

    @FXML
    private void handleUserManagement() {

        if (isPersonnel()) {

            loadView("user-management-view.fxml");
        }
    }

    // ==========================================
    // ODUNC VE IADE ISLEMLERI
    // ==========================================

    @FXML
    private void handleLoanManagement() {

        if (isPersonnel()) {

            loadView("loan-management-view.fxml");
        } else if (isMember()) {
            showContent(new MemberView().loans(activeUser.getId()));
        }
    }

    // ==========================================
    // ENVANTER, REZERVASYON VE AYARLAR
    // ==========================================

    @FXML
    private void handleCirculation() {

        if (isPersonnel()) {

            showContent(new CirculationView(activeUser, new CirculationFacade()).staff());
        } else if (isMember()) {
            showContent(new CirculationView(activeUser, new CirculationFacade()).reservations(false));
        }
    }

    // ==========================================
    // PROFIL ISLEMLERI
    // ==========================================

    @FXML
    private void handleProfileEdit() {

        if (activeUser != null) {

            loadView("profile-edit-view.fxml");
        }
    }

    // ==========================================
    // EKRAN YUKLEME
    // ==========================================

    private void showContent(javafx.scene.Parent pane) {
        contentArea.getChildren().setAll(pane);
        AnchorPane.setTopAnchor(pane, 0.0);
        AnchorPane.setBottomAnchor(pane, 0.0);
        AnchorPane.setLeftAnchor(pane, 0.0);
        AnchorPane.setRightAnchor(pane, 0.0);
    }

    private void loadView(String fxmlFile) {

        try {

            FXMLLoader loader = new FXMLLoader(
                    MainApplication.class.getResource(
                            fxmlFile
                    )
            );

            javafx.scene.Parent pane = loader.load();

            // Profil ekranina aktif kullaniciyi aktar

            if ("user-management-view.fxml".equals(fxmlFile)) {
                UserController controller = loader.getController();
                controller.setActor(activeUser);
            }

            if ("profile-edit-view.fxml".equals(fxmlFile)) {

                ProfileController profileController =
                        loader.getController();

                profileController.initializeProfile(
                        activeUser
                );
            }

            showContent(pane);

        } catch (IOException e) {

            e.printStackTrace();

            contentArea.getChildren().clear();

            Label errorLabel = new Label(
                    "Hata: " + fxmlFile +
                            " yüklenemedi."
            );

            errorLabel.setWrapText(true);

            contentArea.getChildren().add(errorLabel);
        }
    }

    // ==========================================
    // CIKIS YAPMA
    // ==========================================

    @FXML
    private void handleLogout() {

        try {

            Stage currentStage =
                    (Stage) contentArea
                            .getScene()
                            .getWindow();

            FXMLLoader loader = new FXMLLoader(
                    MainApplication.class.getResource(
                            "login-view.fxml"
                    )
            );

            Scene scene = new Scene(
                    loader.load(),
                    950,
                    650
            );

            currentStage.setScene(scene);

            currentStage.setTitle(
                    "Kütüphane Yönetim Sistemi Giriş"
            );

            currentStage.centerOnScreen();

            this.activeUser = null;

        } catch (IOException e) {

            e.printStackTrace();

            System.err.println(
                    "Çıkış yaparken hata oluştu."
            );
        }
    }

    // ==========================================
    // UYGULAMAYI KAPATMA
    // ==========================================

    @FXML
    private void handleExit() {

        Platform.exit();
    }
}