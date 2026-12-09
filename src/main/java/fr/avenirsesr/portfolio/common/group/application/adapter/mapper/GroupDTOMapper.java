package fr.avenirsesr.portfolio.common.group.application.adapter.mapper;

import fr.avenirsesr.portfolio.common.group.application.adapter.dto.GroupDTO;
import fr.avenirsesr.portfolio.common.group.domain.data.GroupReadModel;
import fr.avenirsesr.portfolio.common.institution.application.adapter.mapper.InstitutionReferenceDTOMapper;

public final class GroupDTOMapper {

  private GroupDTOMapper() {}

  public static GroupDTO toDto(GroupReadModel data) {
    return new GroupDTO(
        data.id(),
        data.name(),
        data.type(),
        InstitutionReferenceDTOMapper.toDto(data.institution()),
        GroupReferenceDTOMapper.toDto(data.parent()),
        data.usersCount());
  }

  public static GroupReadModel toReadModel(GroupDTO dto) {
    return new GroupReadModel(
        dto.id(),
        dto.name(),
        dto.type(),
        InstitutionReferenceDTOMapper.toData(dto.institution()),
        GroupReferenceDTOMapper.toData(dto.parent()),
        dto.usersCount());
  }
}
