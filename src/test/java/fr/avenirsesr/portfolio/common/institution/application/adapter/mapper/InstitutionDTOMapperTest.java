package fr.avenirsesr.portfolio.common.institution.application.adapter.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import fr.avenirsesr.portfolio.common.institution.application.adapter.dto.InstitutionDTO;
import fr.avenirsesr.portfolio.common.institution.domain.data.InstitutionData;
import fr.avenirsesr.portfolio.common.institution.domain.model.enums.EInstitutionType;
import fr.avenirsesr.portfolio.common.testutils.BddLogger;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InstitutionDTOMapperTest {

  private final UUID id = UUID.randomUUID();
  private final UUID parentId = UUID.randomUUID();

  @Test
  void shouldMapAnInstitutionToItsDTO() {
    BddLogger.given("a secondary institution and its parent");
    var data = new InstitutionData(id, "IUT de Rennes", EInstitutionType.SECONDARY, parentId);

    BddLogger.when("mapping it to a DTO");
    InstitutionDTO dto = InstitutionDTOMapper.toDto(data);

    BddLogger.then("the id and the parent id should keep their place");
    var expected = new InstitutionDTO(id, "IUT de Rennes", EInstitutionType.SECONDARY, parentId);
    assertEquals(expected, dto);
  }

  @Test
  void shouldMapAnInstitutionDTOToItsData() {
    BddLogger.given("a secondary institution DTO and its parent");
    var dto = new InstitutionDTO(id, "IUT de Rennes", EInstitutionType.SECONDARY, parentId);

    BddLogger.when("mapping it to data");
    InstitutionData data = InstitutionDTOMapper.toData(dto);

    BddLogger.then("the id and the parent id should keep their place");
    var expected = new InstitutionData(id, "IUT de Rennes", EInstitutionType.SECONDARY, parentId);
    assertEquals(expected, data);
  }
}
