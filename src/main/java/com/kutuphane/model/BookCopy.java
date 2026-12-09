package com.kutuphane.model;

public class BookCopy {

    private int id;
    private int bookId;
    private BookState state;

    public BookCopy(int id, int bookId, String status) {
        this.id = id;
        this.bookId = bookId;
        setStatus(status);
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getBookId() {
        return bookId;
    }

    public String getStatus() {
        return state.getStatus();
    }

    private void setStatus(String status) {
        state = switch (status) {
            case "AVAILABLE" -> new AvailableState();
            case "LOANED" -> new LoanedState();
            case "RESERVED" -> new ReservedState();
            case "LOST" -> new LostState();
            case "DAMAGED" -> new DamagedState();
            default -> throw new IllegalArgumentException(
                    "Geçersiz kitap durumu");
        };
    }

    // Ödünç verme
    public boolean borrow() {
        if (!state.canBorrow()) return false;

        state = new LoanedState();
        return true;
    }

    // İade alma
    public boolean returnBook() {
        if (!state.canReturn()) return false;

        state = new AvailableState();
        return true;
    }

    // Rezerve etme
    public boolean releaseReservation() {
        if (!(state instanceof ReservedState)) return false;
        state = new AvailableState();
        return true;
    }

    public boolean borrowReserved() {
        return releaseReservation() && borrow();
    }

    public boolean reserve() {
        if (!state.canReserve()) return false;

        state = new ReservedState();
        return true;
    }

    // Kayıp olarak işaretleme
    public boolean markLost() {
        if (!(state instanceof AvailableState)) return false;

        state = new LostState();
        return true;
    }

    // Hasarlı olarak işaretleme
    public boolean markDamaged() {
        if (!(state instanceof AvailableState)) return false;

        state = new DamagedState();
        return true;
    }

    // Bulunan veya onarılan kitabı rafa alma
    public boolean restore() {
        if (!(state instanceof LostState)
                && !(state instanceof DamagedState)) {
            return false;
        }

        state = new AvailableState();
        return true;
    }
}