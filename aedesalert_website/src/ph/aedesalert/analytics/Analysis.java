package ph.aedesalert.analytics;

import java.util.List;

import ph.aedesalert.model.Locality;

/** Everything the system knows about one locality: the weekly series, the latest week and the trend. */
public record Analysis(Locality locality, List<WeekPoint> series, WeekPoint latest, Trend trend, double zScore) {}
