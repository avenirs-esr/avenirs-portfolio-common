package fr.avenirsesr.portfolio.common.dataset;

/**
 * Data every environment needs, production included (roles, default configuration...), as opposed
 * to the demo data of the {@link Dataset}. Run at each startup, after the dataset, and after a
 * reset: an implementation must be idempotent and never overwrite what an administrator changed.
 * Several implementations are ordered with {@code @Order}.
 */
public interface ReferenceData {

  void initialize();
}
