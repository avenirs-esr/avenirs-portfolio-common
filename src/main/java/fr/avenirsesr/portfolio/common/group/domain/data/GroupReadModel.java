package fr.avenirsesr.portfolio.common.group.domain.data;

import fr.avenirsesr.portfolio.common.group.domain.model.enums.EGroupType;
import fr.avenirsesr.portfolio.common.institution.domain.data.InstitutionReferenceData;
import java.util.UUID;

public record GroupReadModel(
    UUID id,
    String name,
    EGroupType type,
    InstitutionReferenceData institution,
    GroupReferenceData parent,
    int usersCount) {}
