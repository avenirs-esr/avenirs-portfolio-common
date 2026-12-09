package fr.avenirsesr.portfolio.common.group.domain.data;

import fr.avenirsesr.portfolio.common.group.domain.model.enums.EGroupType;
import java.util.UUID;

public record GroupReferenceData(UUID id, String name, EGroupType type) {}
