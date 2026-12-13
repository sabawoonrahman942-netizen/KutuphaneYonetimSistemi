import com.kutuphane.model.BookCopy;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * State deseni: fiziksel kopyanın durum geçişlerini sınar.
 */
class BookCopyStateTest {

    @Test void availableCopyCanBeBorrowedAndReturned() {
        var copy = new BookCopy(1, 1, "AVAILABLE");
        assertTrue(copy.borrow());
        assertEquals("LOANED", copy.getStatus());
        assertTrue(copy.returnBook());
        assertEquals("AVAILABLE", copy.getStatus());
    }

    @Test void loanedCopyRejectsInvalidTransitions() {
        var copy = new BookCopy(2, 1, "LOANED");
        assertFalse(copy.borrow());
        assertFalse(copy.reserve());
        assertFalse(copy.markLost());
        assertFalse(copy.markDamaged());
        assertFalse(copy.restore());
        assertEquals("LOANED", copy.getStatus());
    }

    @Test void availableCopyCannotBeReturned() {
        var copy = new BookCopy(3, 1, "AVAILABLE");
        assertFalse(copy.returnBook());
        assertFalse(copy.releaseReservation());
        assertEquals("AVAILABLE", copy.getStatus());
    }

    @Test void reservedCopyIsLentOnlyThroughReservation() {
        var copy = new BookCopy(4, 1, "AVAILABLE");
        assertTrue(copy.reserve());
        assertEquals("RESERVED", copy.getStatus());
        assertFalse(copy.borrow(), "Ayrılmış kopya doğrudan ödünç verilmemeli");
        assertFalse(copy.reserve(), "Aynı kopya ikinci kez ayrılmamalı");
        assertTrue(copy.borrowReserved());
        assertEquals("LOANED", copy.getStatus());
    }

    @Test void cancelledReservationReturnsCopyToShelf() {
        var copy = new BookCopy(5, 1, "RESERVED");
        assertTrue(copy.releaseReservation());
        assertEquals("AVAILABLE", copy.getStatus());
    }

    @Test void lostAndDamagedCopiesCanBeRestored() {
        var lost = new BookCopy(6, 1, "AVAILABLE");
        assertTrue(lost.markLost());
        assertEquals("LOST", lost.getStatus());
        assertFalse(lost.borrow());
        assertFalse(lost.markDamaged());
        assertTrue(lost.restore());
        assertEquals("AVAILABLE", lost.getStatus());

        var damaged = new BookCopy(7, 1, "AVAILABLE");
        assertTrue(damaged.markDamaged());
        assertEquals("DAMAGED", damaged.getStatus());
        assertFalse(damaged.reserve());
        assertTrue(damaged.restore());
        assertEquals("AVAILABLE", damaged.getStatus());
    }

    @Test void unknownStatusIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new BookCopy(8, 1, "BROKEN"));
    }
}
