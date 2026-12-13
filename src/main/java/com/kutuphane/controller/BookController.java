package com.kutuphane.controller;

import com.kutuphane.model.Book;
import com.kutuphane.model.User;
import com.kutuphane.repository.BookRepository;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.time.Year;
import java.util.Locale;
import java.util.Objects;

public class BookController {
    private User actor;

    void setActor(User actor) {
        this.actor = actor;
    }

    @FXML private TextField txtTitle, txtAuthor, txtPublisher;
    @FXML private TextField txtYear, txtISBN, txtQuantity;
    @FXML private TextField txtLocation, txtSearch, txtCategory;
    @FXML private FlowPane bookCardFlowPane;
    @FXML private Label formTitle;

    private final BookRepository bookRepository = new BookRepository();
    private Book selectedBook;

    @FXML
    public void initialize() {
        txtSearch.textProperty().addListener(
                (obs, oldValue, newValue) -> loadBookCards()
        );

        handleClearForm();
    }

    // Kitapları listele ve filtrele
    private void loadBookCards() {
        bookCardFlowPane.getChildren().clear();

        String search = normalize(txtSearch.getText());

        for (Book book : bookRepository.findAll()) {

            if (normalize(book.getTitle()).contains(search)
                    || normalize(book.getAuthor()).contains(search)
                    || normalize(book.getIsbn()).contains(search)
                    || normalize(book.getCategory()).contains(search)) {

                bookCardFlowPane.getChildren().add(createBookCard(book));
            }
        }

        if (bookCardFlowPane.getChildren().isEmpty()) {
            bookCardFlowPane.getChildren().add(
                    new Label("Kitap bulunamadı.")
            );
        }
    }

    private String normalize(String text) {
        return Objects.toString(text, "")
                .trim().toLowerCase(Locale.forLanguageTag("tr"));
    }

    // Kitap kartı oluştur
    private VBox createBookCard(Book book) {

        VBox card = new VBox(8);
        card.setPadding(new Insets(15));
        card.setPrefWidth(230);

        boolean selected = selectedBook != null
                && selectedBook.getId() == book.getId();

        card.setStyle(
                "-fx-background-color: #f8fafc;" +
                        "-fx-background-radius: 10;" +
                        "-fx-border-radius: 10;" +
                        "-fx-border-color: " +
                        (selected ? "#16836d" : "#dbe3eb") + ";" +
                        "-fx-border-width: 2;" +
                        "-fx-cursor: hand;"
        );

        Label title = new Label(book.getTitle());
        title.setWrapText(true);
        title.setStyle("-fx-font-size: 17px; -fx-font-weight: bold; -fx-text-fill: #102c3c;");

        Label author = new Label(book.getAuthor());
        author.setWrapText(true);

        int loans = bookRepository.getLoanCount(book.getId());
        int available = (int) new com.kutuphane.repository.BookCopyRepository().findByBookId(book.getId()).stream()
                .filter(copy -> "AVAILABLE".equals(copy.getStatus())).count();

        Label stock = new Label(
                "Uygun: " + available + " / " + book.getQuantity() + " · Ödünçte: " + loans
        );

        stock.setStyle("-fx-text-fill: "
                + (available > 0 ? "#16836d" : "#963b42") + ";");

        double ratio = book.getQuantity() > 0
                ? (double) available / book.getQuantity() : 0;

        ProgressBar progress = new ProgressBar(
                Math.max(0, Math.min(1, ratio))
        );

        progress.setMaxWidth(Double.MAX_VALUE);
        progress.setStyle("-fx-accent: #16836d;");

        card.getChildren().addAll(
                title, author, new Separator(), stock, progress
        );

        card.setOnMouseClicked(e -> {
            selectBookForForm(book);
            loadBookCards();
        });

        return card;
    }

    // Seçilen kitabı forma aktar
    private void selectBookForForm(Book book) {
        selectedBook = book;

        formTitle.setText("Kitap Düzenle");
        txtTitle.setText(book.getTitle());
        txtAuthor.setText(book.getAuthor());
        txtPublisher.setText(book.getPublisher());
        txtISBN.setText(book.getIsbn());
        txtYear.setText(String.valueOf(book.getYear()));
        txtQuantity.setText(String.valueOf(book.getQuantity()));
        txtLocation.setText(book.getLocation());
        txtCategory.setText(book.getCategory());
    }

    // Kitap ekle veya güncelle
    @FXML
    private void handleSaveBook() {
        if (actor == null || !actor.isStaff()) return;

        if (!validateInput()) {
            showAlert("Kitap bilgilerini doğru şekilde doldurun.");
            return;
        }

        int year = txtYear.getText().isBlank()
                ? 0 : Integer.parseInt(txtYear.getText().trim());

        int quantity = Integer.parseInt(txtQuantity.getText().trim());

        Book book = new Book(
                selectedBook == null ? 0 : selectedBook.getId(),
                txtTitle.getText().trim(),
                txtAuthor.getText().trim(),
                txtISBN.getText().trim(),
                txtPublisher.getText().trim(),
                year, quantity,
                txtLocation.getText().trim()
        );

        book.setCategory(txtCategory.getText().trim());
        if (selectedBook == null) {
            if (bookRepository.save(book) == null) {
                showAlert("Kitap kaydedilemedi. ISBN bilgisini kontrol edin.");
                return;
            }
        } else {

            if (quantity < bookRepository.getLoanCount(book.getId())) {
                showAlert("Adet, ödünçteki kitap sayısından az olamaz.");
                return;
            }

            if (bookRepository.update(book) == null) {
                showAlert("Kitap güncellenemedi. ISBN ve fiziksel kopya kayıtlarını kontrol edin.");
                return;
            }
        }

        handleClearForm();
    }

    // Kitap sil
    @FXML
    private void handleDeleteBook() {
        if (actor == null || !actor.isStaff()) return;

        if (selectedBook == null) {
            showAlert("Önce bir kitap seçin.");
            return;
        }

        if (bookRepository.getLoanCount(selectedBook.getId()) > 0) {
            showAlert("Ödünçte bulunan kitap silinemez.");
            return;
        }

        Alert confirm = new Alert(
                Alert.AlertType.CONFIRMATION,
                selectedBook.getTitle() + " silinsin mi?",
                ButtonType.YES, ButtonType.NO
        );

        if (confirm.showAndWait().orElse(ButtonType.NO) == ButtonType.YES) {
            try {
                bookRepository.delete(selectedBook.getId());
            } catch (IllegalStateException e) {
                showAlert(e.getMessage());
                return;
            }
            handleClearForm();
        }
    }

    // Formu temizle
    @FXML
    private void handleClearForm() {
        selectedBook = null;
        formTitle.setText("Yeni Kitap Kaydı");

        txtTitle.clear();
        txtAuthor.clear();
        txtPublisher.clear();
        txtISBN.clear();
        txtYear.clear();
        txtQuantity.clear();
        txtLocation.clear();
        txtCategory.clear();

        loadBookCards();
    }

    // Veri kontrolü
    private boolean validateInput() {

        if (txtTitle.getText().isBlank()
                || txtAuthor.getText().isBlank()
                || txtISBN.getText().isBlank()) {
            return false;
        }

        try {
            int quantity = Integer.parseInt(txtQuantity.getText().trim());

            int year = txtYear.getText().isBlank()
                    ? 0 : Integer.parseInt(txtYear.getText().trim());

            return quantity > 0 && year >= 0
                    && year <= Year.now().getValue();

        } catch (NumberFormatException e) {
            return false;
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