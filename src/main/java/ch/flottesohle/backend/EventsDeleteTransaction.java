package ch.flottesohle.backend;

import java.time.LocalDate;

import org.minimalj.backend.Backend;
import org.minimalj.repository.query.By;
import org.minimalj.repository.query.FieldOperator;
import org.minimalj.transaction.Transaction;

import ch.flottesohle.model.DanceEvent;

public record EventsDeleteTransaction(LocalDate date) implements Transaction<Integer> {

	@Override
	public Integer execute() {
		return Backend.delete(DanceEvent.class, By.field(DanceEvent.$.date, FieldOperator.lessOrEqual, date));
	}

}
