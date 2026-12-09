package com.kutuphane.controller;

import com.kutuphane.model.Book;
import com.kutuphane.model.BookCopy;
import com.kutuphane.model.User;
import com.kutuphane.repository.*;
import java.sql.SQLException;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

final class CirculationView {
    private final User actor;
    private final CirculationFacade circulation;

    CirculationView(User actor, CirculationFacade circulation) {
        this.actor = actor;
        this.circulation = circulation;
    }

    VBox staff() {
        var tabs = new TabPane(new Tab("Envanter", inventory()),
                new Tab("Rezervasyonlar", reservations(true)), new Tab("Sistem Ayarları", settings()));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        var panel = new VBox(tabs);
        VBox.setVgrow(tabs, Priority.ALWAYS);
        return panel;
    }

    VBox reservations(boolean staff) {
        var list = new ListView<CirculationFacade.Reservation>();
        list.setPlaceholder(new Label("Rezervasyon kaydı yok."));
        var assign = new Button("Sıradaki talebe kopya ayır");
        var cancel = new Button("Seçili talebi iptal et");
        var buttons = staff ? new HBox(8, assign, cancel) : new HBox(8, cancel);
        var panel = panel(new Label("Rezervasyonlar"), list, buttons);
        VBox.setVgrow(list, Priority.ALWAYS);
        Runnable refresh = () -> attempt(() -> list.getItems().setAll(circulation.reservations(actor)));
        circulation.addObserver(refresh);
        refresh.run();
        assign.setOnAction(event -> attempt(() -> circulation.assign(actor, selectedReservation(list))));
        cancel.setOnAction(event -> attempt(() -> circulation.cancel(actor, selectedReservation(list))));
        return panel;
    }

    private VBox inventory() {
        var catalog = new ComboBox<Book>();
        catalog.setPromptText("Kitap seçin");
        catalog.setItems(FXCollections.observableArrayList(new BookRepository().findAll()));
        var list = new ListView<BookCopy>();
        list.setPlaceholder(new Label("Bu kitaba ait kopya yok."));
        list.setCellFactory(view -> new ListCell<>() {
            @Override protected void updateItem(BookCopy copy, boolean empty) {
                super.updateItem(copy, empty);
                setText(empty || copy == null ? null : "#" + copy.getId() + " · " + switch (copy.getStatus()) {
                    case "AVAILABLE" -> "Rafta";
                    case "LOANED" -> "Ödünçte";
                    case "RESERVED" -> "Rezervasyona ayrıldı";
                    case "LOST" -> "Kayıp";
                    case "DAMAGED" -> "Hasarlı";
                    default -> copy.getStatus();
                });
            }
        });
        var add = new Button("Kopya Ekle");
        var lost = new Button("Kayıp");
        var damaged = new Button("Hasarlı");
        var restore = new Button("Rafa Al");
        var panel = panel(new Label("Kitap Kopyaları"), catalog, list, new HBox(8, add, lost, damaged, restore));
        VBox.setVgrow(list, Priority.ALWAYS);
        Runnable refresh = () -> {
            Book book = catalog.getValue();
            list.getItems().clear();
            if (book != null) list.getItems().setAll(new BookCopyRepository().findByBookId(book.getId()));
        };
        catalog.valueProperty().addListener((observable, previous, current) -> refresh.run());
        circulation.addObserver(refresh);
        add.setOnAction(event -> attempt(() -> {
            if (catalog.getValue() == null) throw new IllegalArgumentException("Önce bir kitap seçin.");
            circulation.addCopy(actor, catalog.getValue().getId());
        }));
        lost.setOnAction(event -> changeCopy(list, "LOST"));
        damaged.setOnAction(event -> changeCopy(list, "DAMAGED"));
        restore.setOnAction(event -> changeCopy(list, "AVAILABLE"));
        return panel;
    }

    private VBox settings() {
        var repository = new SettingsRepository();
        var limit = new TextField();
        var days = new TextField();
        var fee = new TextField();
        var save = new Button("Ayarları Kaydet");
        var status = new Label();
        boolean loaded = attempt(() -> {
            var rules = repository.read();
            limit.setText(Integer.toString(rules.maxLoans()));
            days.setText(Integer.toString(rules.loanDays()));
            fee.setText(Double.toString(rules.dailyFine()));
        });
        save.setDisable(!loaded);
        save.setOnAction(event -> {
            status.setText("");
            if (attempt(() -> repository.save(new SettingsRepository.Rules(Integer.parseInt(limit.getText().strip()),
                    Integer.parseInt(days.getText().strip()), Double.parseDouble(fee.getText().strip().replace(',', '.')))))) {
                status.setText("Ayarlar kaydedildi.");
            }
        });
        return panel(new Label("En fazla ödünç kitap"), limit, new Label("Ödünç süresi (gün)"), days,
                new Label("Günlük gecikme cezası (TL)"), fee, save, status);
    }

    private void changeCopy(ListView<BookCopy> list, String status) {
        attempt(() -> {
            BookCopy selected = list.getSelectionModel().getSelectedItem();
            if (selected == null) throw new IllegalArgumentException("Önce bir kopya seçin.");
            circulation.updateCopy(actor, selected.getId(), status);
        });
    }

    private static int selectedReservation(ListView<CirculationFacade.Reservation> list) {
        var selected = list.getSelectionModel().getSelectedItem();
        if (selected == null) throw new IllegalArgumentException("Önce bir rezervasyon seçin.");
        return selected.id();
    }

    private static VBox panel(javafx.scene.Node... nodes) {
        var box = new VBox(10, nodes);
        box.setPadding(new Insets(16));
        return box;
    }

    static boolean attempt(Action action) {
        try {
            action.run();
            return true;
        } catch (NumberFormatException e) {
            new Alert(Alert.AlertType.WARNING, "Ayarları sayı olarak girin.").showAndWait();
        } catch (IllegalArgumentException e) {
            new Alert(Alert.AlertType.WARNING, e.getMessage()).showAndWait();
        } catch (SQLException e) {
            e.printStackTrace();
            new Alert(Alert.AlertType.ERROR, "Veritabanı işlemi tamamlanamadı.").showAndWait();
        }
        return false;
    }

    @FunctionalInterface
    interface Action {
        void run() throws SQLException;
    }
}