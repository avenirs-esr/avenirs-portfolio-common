package fr.avenirsesr.portfolio.common.institution.application.adapter.mapper;

import fr.avenirsesr.portfolio.common.institution.application.adapter.dto.InstitutionDTO;
import fr.avenirsesr.portfolio.common.institution.domain.data.InstitutionReadModel;

public final class InstitutionDTOMapper {

  private InstitutionDTOMapper() {}

  public static InstitutionDTO toDto(InstitutionReadModel data) {
    return new InstitutionDTO(data.id(), data.name(), data.type(), data.parentId());
  }

  public static InstitutionReadModel toReadModel(InstitutionDTO dto) {
    return new InstitutionReadModel(dto.id(), dto.name(), dto.type(), dto.parentId());
  }
}
