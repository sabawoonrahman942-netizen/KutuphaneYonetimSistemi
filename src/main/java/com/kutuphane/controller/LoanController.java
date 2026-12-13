package com.kutuphane.controller;

import com.kutuphane.model.Book;
import com.kutuphane.model.Loan;
import com.kutuphane.model.User;
import com.kutuphane.repository.*;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

public class LoanController {
    private User actor;

    void setActor(User actor) {
        this.actor = actor;
    }

    @FXML private TableView<Loan> loanTable;
    @FXML private TableColumn<Loan, Integer> loanIdColumn;
    @FXML private TableColumn<Loan, String> bookIdColumn;
    @FXML private TableColumn<Loan, String> userIdColumn;
    @FXML private TableColumn<Loan, String> loanDateColumn;
    @FXML private TableColumn<Loan, String> dueDateColumn;
    @FXML private TableColumn<Loan, Integer> copyIdColumn;

    @FXML private ComboBox<User> cmbUser;
    @FXML private ComboBox<Book> cmbBook;
    @FXML private DatePicker datePickerDueDate;

    private final LoanRepository loanRepository = new LoanRepository();
    private final BookRepository bookRepository = new BookRepository();
    private final UserRepository userRepository = new UserRepository();

    private final Map<Integer, String> bookNames = new HashMap<>();
    private final Map<Integer, String> userNames = new HashMap<>();

    private final SettingsRepository settings = new SettingsRepository();

    private final DateTimeFormatter formatter =
            DateTimeFormatter.ofPattern("dd.MM.yyyy");

    @FXML
    public void initialize() {

        // Sütun başlıkları
        loanIdColumn.setText("ID");
        bookIdColumn.setText("Kitap Adı");
        userIdColumn.setText("Üye Adı Soyadı");
        loanDateColumn.setText("Ödünç Tarihi");
        dueDateColumn.setText("Son İade Tarihi");
        copyIdColumn.setText("Kopya ID");

        // Ödünç ID
        loanIdColumn.setCellValueFactory(
                new PropertyValueFactory<>("id"));

        // Kitap adı
        bookIdColumn.setCellValueFactory(data ->
                new SimpleStringProperty(
                        bookNames.getOrDefault(
                                data.getValue().getBookId(),
                                "Kitap bulunamadı")
                ));

        // Üye adı ve soyadı
        userIdColumn.setCellValueFactory(data ->
                new SimpleStringProperty(
                        userNames.getOrDefault(
                                data.getValue().getUserId(),
                                "Üye bulunamadı")
                ));

        // Ödünç tarihi
        loanDateColumn.setCellValueFactory(data ->
                new SimpleStringProperty(
                        formatDate(data.getValue().getLoanDate())
                ));

        // Son iade tarihi
        dueDateColumn.setCellValueFactory(data ->
                new SimpleStringProperty(
                        formatDate(data.getValue().getDueDate())
                ));

        // Fiziksel kopya ID
        copyIdColumn.setCellValueFactory(
                new PropertyValueFactory<>("copyId"));

        // Sütun genişlikleri
        loanIdColumn.setPrefWidth(50);
        bookIdColumn.setPrefWidth(200);
        userIdColumn.setPrefWidth(170);
        loanDateColumn.setPrefWidth(120);
        dueDateColumn.setPrefWidth(120);
        copyIdColumn.setPrefWidth(80);

        loanTable.setPlaceholder(
                new Label("Aktif ödünç kaydı bulunamadı."));

        loadComboBoxData();
        loadLoans();

        try {
            datePickerDueDate.setValue(LocalDate.now().plusDays(settings.read().loanDays()));
        } catch (java.sql.SQLException e) {
            showAlert("Ödünç ayarları okunamadı.", false);
        }
    }

    // Tarih biçimini düzenle
    private String formatDate(String date) {

        if (date == null || date.isBlank()) {
            return "";
        }

        return LocalDate.parse(date).format(formatter);
    }

    // Üye ve kitap listesini doldur
    private void loadComboBoxData() {

        cmbUser.setValue(null);
        cmbUser.getItems().clear();
        cmbUser.setDisable(true);
        userNames.clear();
        try {
            var members = userRepository.findMembers();
            cmbUser.getItems().setAll(members);
            for (User member : members) userNames.put(member.getId(), member.getFullName());
            if (members.isEmpty()) {
                showAlert("Kayıtlı üye yok. Kullanıcılar ekranından önce bir üye ekleyin.", false);
            } else {
                cmbUser.setDisable(false);
            }
        } catch (java.sql.SQLException e) {
            e.printStackTrace();
            showAlert("Üyeler veritabanından okunamadı: " + e.getMessage(), false);
        }

        cmbBook.setItems(FXCollections.observableArrayList(
                bookRepository.findAll().stream()
                        .toList()
        ));

        cmbUser.setConverter(new StringConverter<User>() {

            public String toString(User user) {

                return user == null ? "" :
                        user.getFullName()
                                + " (" + user.getUsername() + ")";
            }

            public User fromString(String text) {
                return null;
            }
        });

        cmbBook.setConverter(new StringConverter<Book>() {

            public String toString(Book book) {

                return book == null ? "" : book.getTitle();
            }

            public Book fromString(String text) {
                return null;
            }
        });
    }

    // Aktif ödünç kayıtlarını listele
    private void loadLoans() {

        bookNames.clear();

        for (Book book : bookRepository.findAll()) {
            bookNames.put(book.getId(), book.getTitle());
        }

        loanTable.setItems(FXCollections.observableArrayList(
                loanRepository.findAllActiveLoans()
        ));

        loanTable.refresh();
    }

    // Ödünç kitap verme
    @FXML
    private void handleLoanBook() {
        if (actor == null || !actor.isStaff()) return;

        User user = cmbUser.getValue();
        Book book = cmbBook.getValue();
        LocalDate dueDate = datePickerDueDate.getValue();
        LocalDate today = LocalDate.now();

        if (user == null || book == null || dueDate == null) {

            showAlert("Üye, kitap ve iade tarihi seçiniz.", false);
            return;
        }

        if (!"UYE".equals(user.getRole())) {

            showAlert("Sadece üyeler kitap ödünç alabilir.", false);
            return;
        }

        try {
            var rules = settings.read();
            if (!dueDate.isAfter(today) || dueDate.isAfter(today.plusDays(rules.loanDays()))) {
                showAlert("İade tarihi en fazla " + rules.loanDays() + " gün sonrası olabilir.", false);
                return;
            }
            long activeCount = loanRepository.findAllActiveLoans().stream()
                    .filter(loan -> loan.getUserId() == user.getId()).count();
            if (activeCount >= rules.maxLoans()) {
                showAlert("Üye en fazla " + rules.maxLoans() + " kitap ödünç alabilir.", false);
                return;
            }
        } catch (java.sql.SQLException e) {
            showAlert("Ödünç ayarları okunamadı.", false);
            return;
        }

        Loan loan = new Loan(
                0,
                book.getId(),
                user.getId(),
                today.toString(),
                dueDate.toString(),
                null
        );

        if (loanRepository.save(loan) != null) {

            showAlert("Kitap başarıyla ödünç verildi.", true);

            loadComboBoxData();
            loadLoans();

        } else {

            showAlert("Ödünç verilemedi. Bekleyen rezervasyon varsa önce sıradaki talebe kopya ayırın. Kopya ve üye uygunluğunu kontrol edin.", false);
        }
    }

    // Kitap iade alma
    @FXML
    private void handleReturnBook() {
        if (actor == null || !actor.isStaff()) return;

        Loan loan = loanTable.getSelectionModel().getSelectedItem();

        if (loan == null) {

            showAlert("İade edilecek kaydı seçiniz.", false);
            return;
        }

        if (loanRepository.completeLoan(loan.getId())) {

            showAlert("Kitap başarıyla iade alındı.", true);

            loadComboBoxData();
            loadLoans();

        } else {

            showAlert("İade işlemi başarısız.", false);
        }
    }

    // Bilgilendirme mesajı
    private void showAlert(String message, boolean success) {

        Alert alert = new Alert(success
                ? Alert.AlertType.INFORMATION
                : Alert.AlertType.WARNING);

        alert.setTitle(success ? "Başarılı" : "Uyarı");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}