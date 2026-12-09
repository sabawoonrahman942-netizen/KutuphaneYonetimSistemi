package com.kutuphane.controller;

import com.kutuphane.repository.MemberRepository;
import com.kutuphane.repository.CirculationFacade;
import com.kutuphane.model.User;
import javafx.scene.control.Button;
import com.kutuphane.repository.MemberRepository.CatalogEntry;
import com.kutuphane.repository.MemberRepository.LoanEntry;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.scene.layout.Priority;

import java.sql.SQLException;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

final class MemberView {
    private static final Locale TURKISH = Locale.forLanguageTag("tr-TR");
    private final MemberRepository repository = new MemberRepository();

    VBox catalog(User actor) {
        var search = new TextField();
        search.setPromptText("Kitap adı, yazar, ISBN veya kategori");
        var table = new TableView<CatalogEntry>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Kitap bulunamadı."));
        column(table, "Kitap", CatalogEntry::title);
        column(table, "Yazar", CatalogEntry::author);
        column(table, "ISBN", CatalogEntry::isbn);
        column(table, "Kategori", CatalogEntry::category);
        column(table, "Raf / Bölüm", CatalogEntry::location);
        column(table, "Toplam", CatalogEntry::total);
        column(table, "Ödünçte", CatalogEntry::loaned);
        column(table, "Uygun", CatalogEntry::available);
        var request = new Button("Seçili Kitabı Rezerve Et");
        var status = new Label();
        var facade = new CirculationFacade();
        request.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        request.setOnAction(event -> {
            status.setText("");
            var selected = table.getSelectionModel().getSelectedItem();
            if (selected != null && CirculationView.attempt(() -> facade.request(actor, selected.id()))) {
                status.setText("Rezervasyon talebi sıraya alındı.");
            }
        });
        var panel = new VBox(12, new Label("Kitap Kataloğu"), search, table, request, status);
        panel.setPadding(new Insets(16));
        VBox.setVgrow(table, Priority.ALWAYS);

        try {
            var books = new FilteredList<>(FXCollections.observableArrayList(repository.findCatalog()));
            table.setItems(books);
            search.textProperty().addListener((observable, oldValue, newValue) -> {
                String query = normalize(newValue);
                books.setPredicate(book -> Stream.of(book.title(), book.author(), book.isbn(), book.category())
                        .map(MemberView::normalize).anyMatch(value -> value.contains(query)));
            });
        } catch (SQLException e) {
            table.setPlaceholder(new Label("Kitap kataloğu yüklenemedi."));
            search.setDisable(true);
            e.printStackTrace();
        }
        return panel;
    }

    VBox loans(int memberId) {
        var active = loanTable(false);
        var history = loanTable(true);
        var activeTab = new Tab("Aktif Ödünçler", active);
        var historyTab = new Tab("İade Geçmişi", history);
        var tabs = new TabPane(activeTab, historyTab);
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        var panel = new VBox(12, new Label("Ödünçlerim"),
                new Label("Aktif ödünçlerde ceza tutarı bugüne göre hesaplanır."), tabs);
        panel.setPadding(new Insets(16));
        VBox.setVgrow(tabs, Priority.ALWAYS);

        try {
            for (LoanEntry loan : repository.findLoans(memberId)) {
                if (loan.returned() == null) {
                    active.getItems().add(loan);
                } else {
                    history.getItems().add(loan);
                }
            }
        } catch (SQLException e) {
            active.setPlaceholder(new Label("Ödünç kayıtları yüklenemedi."));
            history.setPlaceholder(new Label("İade geçmişi yüklenemedi."));
            e.printStackTrace();
        }
        return panel;
    }

    private TableView<LoanEntry> loanTable(boolean history) {
        var table = new TableView<LoanEntry>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label(history ? "Henüz iade kaydınız yok." : "Aktif ödüncünüz yok."));
        column(table, "Kitap", LoanEntry::title);
        column(table, "Ödünç Tarihi", LoanEntry::borrowed);
        column(table, "Son İade Tarihi", LoanEntry::due);
        if (history) {
            column(table, "İade Tarihi", LoanEntry::returned);
        }
        column(table, "Gecikme (gün)", LoanEntry::lateDays);
        column(table, history ? "Kayıtlı Ceza (TL)" : "Tahmini Ceza (TL)",
                loan -> String.format(TURKISH, "%.2f", loan.fine()));
        return table;
    }

    private static String normalize(String value) {
        return Objects.toString(value, "").strip().toLowerCase(TURKISH);
    }

    private static <R, V> void column(TableView<R> table, String title, Function<R, V> value) {
        var column = new TableColumn<R, V>(title);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
        table.getColumns().add(column);
    }
}
