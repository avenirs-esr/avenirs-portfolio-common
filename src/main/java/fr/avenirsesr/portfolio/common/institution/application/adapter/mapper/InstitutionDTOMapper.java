package fr.avenirsesr.portfolio.common.institution.application.adapter.mapper;

import fr.avenirsesr.portfolio.common.institution.application.adapter.dto.InstitutionDTO;
import fr.avenirsesr.portfolio.common.institution.domain.data.InstitutionData;

public final class InstitutionDTOMapper {

  private InstitutionDTOMapper() {}

  public static InstitutionDTO toDto(InstitutionData data) {
    return new InstitutionDTO(data.id(), data.name(), data.type(), data.parentId());
  }

  public static InstitutionData toData(InstitutionDTO dto) {
    return new InstitutionData(dto.id(), dto.name(), dto.type(), dto.parentId());
  }
}
