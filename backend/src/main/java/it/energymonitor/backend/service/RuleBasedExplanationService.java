package it.energymonitor.backend.service;

import it.energymonitor.backend.domain.AnomalyType;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

/**
 * Spiegazione di un'anomalia calcolata con regole fisse, sempre disponibile e senza servizi
 * esterni. Funzione pura: stesso input, stesso testo. Usa solo dati derivati (grandezza, valori,
 * limite, istanti), mai dati identificativi del dispositivo.
 */
@Service
public class RuleBasedExplanationService {

	/** Numero massimo di misure precedenti considerate per andamento e persistenza. */
	public static final int RECENT_MEASUREMENTS = 24;
	/** Misure precedenti minime per confrontare la prima e la seconda metà della serie. */
	static final int MIN_MEASUREMENTS_FOR_TREND = 2;
	/** Variazione relativa tra le medie sotto la quale l'andamento è considerato stabile. */
	static final double TREND_TOLERANCE = 0.05;
	static final String CLOSING = "Spiegazione di supporto: non modifica dati né soglie.";

	private static final double PERCENT = 100.0;
	private static final String NUMBER_PATTERN = "0.##";
	private static final DateTimeFormatter WHEN =
			DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm 'UTC'").withZone(ZoneOffset.UTC);

	/** Dati dell'anomalia utili alla spiegazione, senza identificativi. */
	public record AnomalyFacts(
			String quantity,
			double measuredValue,
			String unit,
			double limitValue,
			AnomalyType type,
			Instant occurredAt) {
	}

	/** Valore di una misura precedente con il suo istante. */
	public record RecentValue(Instant measuredAt, double value) {
	}

	/**
	 * Testo di 2–4 frasi in italiano: scostamento dal limite, andamento delle misure precedenti
	 * (in ordine cronologico, dalla più vecchia), persistenza del superamento e frase di chiusura.
	 */
	public String explain(AnomalyFacts facts, List<RecentValue> previous) {
		StringBuilder text = new StringBuilder(describeExcess(facts));
		if (previous.isEmpty()) {
			text.append(" Non ci sono misure precedenti di questa grandezza per lo stesso dispositivo:"
					+ " non è possibile valutare l'andamento.");
		} else {
			text.append(' ').append(describeTrend(facts, previous));
			text.append(' ').append(describePersistence(facts, previous));
		}
		return text.append(' ').append(CLOSING).toString();
	}

	private static String describeExcess(AnomalyFacts facts) {
		double excess = Math.abs(facts.measuredValue() - facts.limitValue());
		String direction = facts.type() == AnomalyType.ABOVE_MAX
				? "oltre il massimo consentito di "
				: "sotto il minimo consentito di ";
		String percentage = facts.limitValue() == 0
				? ""
				: " (" + format(excess / Math.abs(facts.limitValue()) * PERCENT) + "%)";
		return "Il " + WHEN.format(facts.occurredAt()) + " la grandezza " + facts.quantity()
				+ " ha registrato " + withUnit(facts.measuredValue(), facts) + ", " + direction
				+ withUnit(facts.limitValue(), facts) + ": lo scostamento è di "
				+ withUnit(excess, facts) + percentage + ".";
	}

	private static String describeTrend(AnomalyFacts facts, List<RecentValue> previous) {
		int count = previous.size();
		if (count < MIN_MEASUREMENTS_FOR_TREND) {
			return "È disponibile una sola misura precedente (" + withUnit(previous.get(0).value(), facts)
					+ "): troppo poco per valutare l'andamento.";
		}
		int half = count / 2;
		double firstAverage = average(previous.subList(0, half));
		double secondAverage = average(previous.subList(half, count));
		String averages = " (media da " + withUnit(firstAverage, facts) + " a "
				+ withUnit(secondAverage, facts) + ")";
		return "Nelle " + count + " misure precedenti l'andamento era "
				+ trend(firstAverage, secondAverage) + averages + ".";
	}

	private static String trend(double firstAverage, double secondAverage) {
		double tolerance = TREND_TOLERANCE * Math.max(Math.abs(firstAverage), Math.abs(secondAverage));
		double change = secondAverage - firstAverage;
		if (Math.abs(change) <= tolerance) {
			return "stabile";
		}
		return change > 0 ? "in salita" : "in discesa";
	}

	private static String describePersistence(AnomalyFacts facts, List<RecentValue> previous) {
		long beyond = previous.stream().filter(value -> isBeyondLimit(facts, value.value())).count();
		int count = previous.size();
		if (beyond == 0) {
			return "Nessuna delle " + count + " misure precedenti superava il limite: si tratta di un"
					+ " episodio isolato.";
		}
		return beyond + " delle " + count + " misure precedenti superavano già il limite: il"
				+ " superamento è persistente.";
	}

	private static boolean isBeyondLimit(AnomalyFacts facts, double value) {
		return facts.type() == AnomalyType.ABOVE_MAX
				? value > facts.limitValue()
				: value < facts.limitValue();
	}

	private static double average(List<RecentValue> values) {
		return values.stream().mapToDouble(RecentValue::value).average().orElse(0);
	}

	private static String withUnit(double value, AnomalyFacts facts) {
		return format(value) + " " + facts.unit();
	}

	/** Numeri in formato italiano con al massimo due decimali (es. 7,5). */
	static String format(double value) {
		return new DecimalFormat(NUMBER_PATTERN, DecimalFormatSymbols.getInstance(Locale.ITALIAN))
				.format(value);
	}
}
