package fr.avenirsesr.portfolio.common.institution.domain.data;

import fr.avenirsesr.portfolio.common.institution.domain.model.enums.EInstitutionType;
import java.util.UUID;

public record InstitutionReadModel(UUID id, String name, EInstitutionType type, UUID parentId) {}
