package fr.avenirsesr.portfolio.common.group.application.adapter.mapper;

import fr.avenirsesr.portfolio.common.group.application.adapter.dto.GroupReferenceDTO;
import fr.avenirsesr.portfolio.common.group.domain.data.GroupReferenceData;

public final class GroupReferenceDTOMapper {

  private GroupReferenceDTOMapper() {}

  public static GroupReferenceDTO toDto(GroupReferenceData data) {
    return data == null ? null : new GroupReferenceDTO(data.id(), data.name(), data.type());
  }

  public static GroupReferenceData toData(GroupReferenceDTO dto) {
    return dto == null ? null : new GroupReferenceData(dto.id(), dto.name(), dto.type());
  }
}
