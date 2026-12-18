package ch.flottesohle.backend;

import java.time.LocalDate;

import org.minimalj.backend.Backend;
import org.minimalj.repository.query.By;
import org.minimalj.repository.query.FieldOperator;
import org.minimalj.transaction.Role;
import org.minimalj.transaction.Transaction;

import ch.flottesohle.model.DanceEvent;
import ch.flottesohle.model.partner.DancePartner;

/**
 * Löscht alle Anlässe bis und mit dem angegebenen Datum. Die Einträge der Tanzpartner, die auf diese Anlässe
 * verweisen, werden vorher entfernt, sonst verhindern die Foreign Keys das Löschen.
 */
@Role("admin")
public record EventsDeleteTransaction(LocalDate date) implements Transaction<Integer> {

	@Override
	public Integer execute() {
		for (DancePartner partner : Backend.find(DancePartner.class, By.ALL)) {
			boolean changed = partner.events.removeIf(event -> event.danceEvent == null || !event.danceEvent.date.isAfter(date));
			if (changed) {
				Backend.update(partner);
			}
		}
		return Backend.delete(DanceEvent.class, By.field(DanceEvent.$.date, FieldOperator.lessOrEqual, date));
	}

}
