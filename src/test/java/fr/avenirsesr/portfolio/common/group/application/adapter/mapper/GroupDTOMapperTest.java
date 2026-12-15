package fr.avenirsesr.portfolio.common.group.application.adapter.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import fr.avenirsesr.portfolio.common.group.application.adapter.dto.GroupDTO;
import fr.avenirsesr.portfolio.common.group.application.adapter.dto.GroupReferenceDTO;
import fr.avenirsesr.portfolio.common.group.domain.data.GroupReadModel;
import fr.avenirsesr.portfolio.common.group.domain.data.GroupReferenceData;
import fr.avenirsesr.portfolio.common.group.domain.model.enums.EGroupType;
import fr.avenirsesr.portfolio.common.institution.application.adapter.dto.InstitutionReferenceDTO;
import fr.avenirsesr.portfolio.common.institution.domain.data.InstitutionReferenceData;
import fr.avenirsesr.portfolio.common.testutils.BddLogger;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GroupDTOMapperTest {

  private final UUID id = UUID.randomUUID();
  private final UUID institutionId = UUID.randomUUID();
  private final UUID parentId = UUID.randomUUID();

  @Test
  void shouldMapAGroupToItsDTO() {
    BddLogger.given("a group with its institution and its parent");
    var data =
        new GroupReadModel(
            id,
            "BUT Informatique - Parcours IA",
            EGroupType.PROGRAM_OPTION,
            new InstitutionReferenceData(institutionId, "IUT de Rennes"),
            new GroupReferenceData(parentId, "BUT Informatique", EGroupType.PROGRAM),
            42);

    BddLogger.when("mapping it to a DTO");
    GroupDTO dto = GroupDTOMapper.toDto(data);

    BddLogger.then("every field and reference should be carried");
    var expected =
        new GroupDTO(
            id,
            "BUT Informatique - Parcours IA",
            EGroupType.PROGRAM_OPTION,
            new InstitutionReferenceDTO(institutionId, "IUT de Rennes"),
            new GroupReferenceDTO(parentId, "BUT Informatique", EGroupType.PROGRAM),
            42);
    assertEquals(expected, dto);
  }

  @Test
  void shouldMapAGroupDTOToItsReadModel() {
    BddLogger.given("a group DTO with its institution and its parent");
    var dto =
        new GroupDTO(
            id,
            "BUT Informatique - Parcours IA",
            EGroupType.PROGRAM_OPTION,
            new InstitutionReferenceDTO(institutionId, "IUT de Rennes"),
            new GroupReferenceDTO(parentId, "BUT Informatique", EGroupType.PROGRAM),
            42);

    BddLogger.when("mapping it to a read model");
    GroupReadModel data = GroupDTOMapper.toReadModel(dto);

    BddLogger.then("every field and reference should be carried");
    var expected =
        new GroupReadModel(
            id,
            "BUT Informatique - Parcours IA",
            EGroupType.PROGRAM_OPTION,
            new InstitutionReferenceData(institutionId, "IUT de Rennes"),
            new GroupReferenceData(parentId, "BUT Informatique", EGroupType.PROGRAM),
            42);
    assertEquals(expected, data);
  }

  @Test
  void shouldKeepTheMissingReferencesNullInBothDirections() {
    BddLogger.given("a group without institution nor parent, as read model and as DTO");
    var data = new GroupReadModel(id, "Groupe A", EGroupType.STUDENT_GROUP, null, null, 3);
    var dto = new GroupDTO(id, "Groupe A", EGroupType.STUDENT_GROUP, null, null, 3);

    BddLogger.when("mapping each one to the other");
    GroupDTO mappedDto = GroupDTOMapper.toDto(data);
    GroupReadModel mappedData = GroupDTOMapper.toReadModel(dto);

    BddLogger.then("the references should stay null");
    assertEquals(dto, mappedDto);
    assertEquals(data, mappedData);
  }
}
