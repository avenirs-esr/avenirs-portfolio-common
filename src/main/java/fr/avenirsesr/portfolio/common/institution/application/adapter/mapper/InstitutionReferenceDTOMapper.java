package fr.avenirsesr.portfolio.common.institution.application.adapter.mapper;

import fr.avenirsesr.portfolio.common.institution.application.adapter.dto.InstitutionReferenceDTO;
import fr.avenirsesr.portfolio.common.institution.domain.data.InstitutionReferenceData;

public final class InstitutionReferenceDTOMapper {

  private InstitutionReferenceDTOMapper() {}

  public static InstitutionReferenceDTO toDto(InstitutionReferenceData data) {
    return data == null ? null : new InstitutionReferenceDTO(data.id(), data.name());
  }

  public static InstitutionReferenceData toData(InstitutionReferenceDTO dto) {
    return dto == null ? null : new InstitutionReferenceData(dto.id(), dto.name());
  }
}
