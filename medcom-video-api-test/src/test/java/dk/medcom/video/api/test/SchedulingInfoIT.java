package dk.medcom.video.api.test;

import dk.medcom.video.api.api.CreateMeetingDto;
import dk.medcom.video.api.dao.entity.GuestMicrophone;
import dk.medcom.video.api.api.MeetingDto;
import dk.medcom.video.api.api.SchedulingInfoDto;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.client.ClientBuilder;
import jakarta.ws.rs.core.UriBuilder;
import org.json.JSONException;
import org.json.JSONObject;
import org.openapitools.client.ApiClient;
import org.openapitools.client.ApiException;
import org.openapitools.client.api.VideoMeetingsApi;
import org.openapitools.client.api.VideoSchedulingInformationApi;
import org.openapitools.client.model.*;
import org.junit.jupiter.api.Test;

import jakarta.ws.rs.client.Entity;
import jakarta.ws.rs.core.MediaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.sql.*;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Calendar;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

public class SchedulingInfoIT extends IntegrationWithOrganisationServiceTest {
	private final VideoSchedulingInformationApi schedulingInfoApi;

	public SchedulingInfoIT() {
		var apiClient = new ApiClient()
				.setBasePath(String.format("http://%s:%s/api", videoApi.getHost(), videoApiPort))
				.setOffsetDateTimeFormat(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss X"));

		schedulingInfoApi = new VideoSchedulingInformationApi(apiClient);
	}

	@Test
	public void testCanReadSchedulingInfo() {
		var result = getClient()
				.path("scheduling-info")
				.path("7cc82183-0d47-439a-a00c-38f7a5a01fc3")
				.request()
				.get(SchedulingInfoDto.class);

		assertNotNull(result);
		assertNotNull(result.meetingDetails.getShortId());
		assertEquals("https://video.link/" + result.meetingDetails.getShortId(), result.getShortLink());
		assertEquals(result.getShortLink(), result.getShortlink());
		assertEquals(result.meetingDetails.getShortLink(), result.meetingDetails.getShortlink());
		assertEquals("custom_portal_guest", result.getCustomPortalGuest());
		assertEquals("custom_portal_host", result.getCustomPortalHost());
		assertEquals("return_url", result.getReturnUrl());
		assertEquals(DirectMedia.NEVER.toString(), result.getDirectMedia().toString());
		assertEquals("call_type", result.getCallType());
	}

	@Test
	void testSchedulingInfoUuidGet_WithProvisionerRoles_CanReadOutsideOfUserOrganisationTree() {
		var result = getClient()
				.path("scheduling-info")
				.path("7cc82183-0d47-439a-a00c-38f7a5a01fc6") //In new provisioner company
				.request()
				.header("session-data", buildHeaderWithRole("dk:medcom:role:provisioner"))
				.get(SchedulingInfoDto.class);

		assertNotNull(result);
		assertEquals("1243@test.dk", result.getUriWithDomain());
	}

	@Test
	void testSchedulingInfoUuidGet_WithAdminRole_CannotReadOutsideOfUserOrganisationTree() {
		assertThrows(ForbiddenException.class, () -> getClient()
				.path("scheduling-info")
				.path("7cc82183-0d47-439a-a00c-38f7a5a01fc6") //In new provisioner company
				.request()
				.header("session-data", buildHeaderWithRole("dk:medcom:role:admin"))
				.get(SchedulingInfoDto.class));
	}

	@Test
	void testSchedulingInfoUuidGet_WithAdminRole_CanReadFromUserOrganisationTree() {
		var result = getClient()
				.path("scheduling-info")
				.path("7cc82183-0d47-439a-a00c-38f7a5a01fce") //In test-org
				.request()
				.header("session-data", buildHeaderWithRole("dk:medcom:role:admin"))
				.get(SchedulingInfoDto.class);

		assertNotNull(result);
		assertEquals("1232@test.dk", result.getUriWithDomain());
	}

	@Test
	void testSchedulingInfoUuidGet_WithUserRole_CannotReadOutsideOfUserOrganisationTree() {
		assertThrows(ForbiddenException.class, () -> getClient()
				.path("scheduling-info")
				.path("7cc82183-0d47-439a-a00c-38f7a5a01fce") //In test-org
				.request()
				.header("session-data", buildHeaderWithRole("dk:medcom:role:user"))
				.get(SchedulingInfoDto.class));
	}

	@Test
	void testSchedulingInfoUuidGet_WithUserRole_CanReadFromUserOrganisation() {
		var result = getClient()
				.path("scheduling-info")
				.path("7cc82183-0d47-439a-a00c-38f7a5a01fc4") //In pool-test-org
				.request()
				.header("session-data", buildHeaderWithRole("dk:medcom:role:user"))
				.get(SchedulingInfoDto.class);

		assertNotNull(result);
		assertEquals("1210@test.dk", result.getUriWithDomain());
	}

	@Test
	public void testGetSchedulingInfoProvision() {
		var result = getClient()
				.path("scheduling-info-provision")
				.request()
				.get(String.class);

		assertNotNull(result);
		assertTrue(result.contains("AWAITS_PROVISION"));
		assertFalse(result.contains("PROVISIONED_OK"));

		assertTrue(result.contains("\"uriWithDomain\":\"1231@test.dk\""));
		assertTrue(result.contains("\"uriWithDomain\":\"1241@test.dk\""));
		assertFalse(result.contains("\"uriWithDomain\":\"1242@test.dk\""));
	}

	@Test
	public void testGetSchedulingInfoProvisionDefaultValues() {
		// Given
		var createMeeting = new CreateMeetingDto();
		createMeeting.setDescription("This is a description");
		var now = Calendar.getInstance();
		Calendar start = (Calendar) now.clone();
		start.add(Calendar.MINUTE, 3);
		Calendar end = (Calendar) now.clone();
		end.add(Calendar.HOUR, 1);

		createMeeting.setStartTime(start.getTime());
		createMeeting.setEndTime(end.getTime());
		createMeeting.setSubject("This is a subject!");
		createMeeting.setGuestMicrophone(GuestMicrophone.muted);

		var createResponse = getClient()
				.path("meetings")
				.request(MediaType.APPLICATION_JSON_TYPE)
				.post(Entity.entity(createMeeting, MediaType.APPLICATION_JSON_TYPE), MeetingDto.class);

		assertNotNull(createResponse.getUuid());

		//When
		var result = getClient()
				.path("scheduling-info-provision")
				.request()
				.get(String.class);

		//Then
		assertNotNull(result);

		JsonNode json = new ObjectMapper().readTree(result);
		JsonNode schedulingInfo = json.get("_embedded").get("schedulingInfoDtoList").get(2);

		Consumer<String> assertHelperPropertyExists = targetProperty -> assertTrue(schedulingInfo.has(targetProperty), "\"" + targetProperty + "\" does not appear in content:\n" + schedulingInfo.toPrettyString());

		assertHelperPropertyExists.accept("vmrType");
		assertHelperPropertyExists.accept("hostView");
		assertHelperPropertyExists.accept("guestView");
		assertHelperPropertyExists.accept("vmrQuality");
		assertHelperPropertyExists.accept("enableOverlayText");
		assertHelperPropertyExists.accept("guestsCanPresent");
		assertHelperPropertyExists.accept("forcePresenterIntoMain");
		assertHelperPropertyExists.accept("forceEncryption");
		assertHelperPropertyExists.accept("muteAllGuests");

		assertEquals("conference", schedulingInfo.get("vmrType").asString());
		assertEquals("one_main_seven_pips", schedulingInfo.get("hostView").asString());
		assertEquals("one_main_seven_pips", schedulingInfo.get("guestView").asString());
		assertEquals("sd", schedulingInfo.get("vmrQuality").asString());
		assertTrue(schedulingInfo.get("enableOverlayText").asBoolean());
		assertTrue(schedulingInfo.get("guestsCanPresent").asBoolean());
		assertTrue(schedulingInfo.get("forcePresenterIntoMain").asBoolean());
		assertFalse(schedulingInfo.get("forceEncryption").asBoolean());
		assertFalse(schedulingInfo.get("muteAllGuests").asBoolean());
    }

	private String jsonErrorHelper(String target, String result) {
		return "The content does not contain: [" + target + "]\n\nContent: \"" + result + "\"";

	}

	@Test
	public void testGetSchedulingInfoDeProvision() {
		var result = getClient()
				.path("scheduling-info-deprovision")
				.request()
				.get(String.class);

		assertNotNull(result);
		assertFalse(result.contains("AWAITS_PROVISION"));
		assertTrue(result.contains("PROVISIONED_OK"));

		assertTrue(result.contains("\"uriWithDomain\":\"1239@test.dk\""));
		assertTrue(result.contains("\"uriWithDomain\":\"1243@test.dk\""));
		assertFalse(result.contains("\"uriWithDomain\":\"1244@test.dk\""));
	}

	@Test
	public void testDeprovisionSchedulingInfo() throws ApiException, SQLException {
		// Create scheduling info.
		CreateSchedulingInfo createSchedulingInfo = new CreateSchedulingInfo();
		createSchedulingInfo.setOrganizationId("company 3");
		createSchedulingInfo.setSchedulingTemplateId(4L);

		var createdSchedulingInfo = schedulingInfoApi.schedulingInfoPost(createSchedulingInfo);
		verifyRowExistsInDatabase("select * from scheduling_info where uri_domain = 'test.dk' and uri_without_domain is not null and uuid = '" + createdSchedulingInfo.getUuid() + "'");

		// Deprovision(update) scheduling info
		UpdateSchedulingInfo updateSchedulingInfo = new UpdateSchedulingInfo();
		updateSchedulingInfo.setProvisionStatus(ProvisionStatus.DEPROVISION_OK);
		updateSchedulingInfo.setProvisionStatusDescription("DET GIK GODT");
		updateSchedulingInfo.setProvisionVmrId(UUID.randomUUID().toString());

		var updatedSchedulingInfo = schedulingInfoApi.schedulingInfoUuidPut(createdSchedulingInfo.getUuid(), updateSchedulingInfo);

		verifyRowExistsInDatabase("select * from scheduling_info where uri_domain is null and uri_without_domain is null and uuid = '" + updatedSchedulingInfo.getUuid() + "'");
	}

	@Test
	void testSchedulingInfoGet_WithProvisionerRoles_ReturnsAllSchedulingInfo() {
		var result = getClient()
				.path("scheduling-info")
				.queryParam("from-start-time", "2018-10-02T15:00:00 %2B0100")
				.queryParam("to-end-time", "3025-10-02T15:00:00 %2B0100")
				.request()
				.header("session-data", buildHeaderWithRole("dk:medcom:role:provisioner"))
				.get(String.class);

		assertTrue(result.contains("\"uriWithDomain\":\"1210@test.dk\"")); //pool-test-org
		assertTrue(result.contains("\"uriWithDomain\":\"1230@test.dk\""), //test-org
				"Expects the result to include scheduling info from a sub organisation");
		assertTrue(result.contains("\"uriWithDomain\":\"1231@test.dk\""), //another-test-org
				"Expects the result to include scheduling info from a different organisation");
	}

	@Test
	void testSchedulingInfoGet_WithAdminRole_ReturnsSchedulingInfoInTree() {
		var result = getClient()
				.path("scheduling-info")
				.queryParam("from-start-time", "2018-10-02T15:00:00 %2B0100")
				.queryParam("to-end-time", "3025-10-02T15:00:00 %2B0100")
				.request()
				.header("session-data", buildHeaderWithRole("dk:medcom:role:admin"))
				.get(String.class);

		assertTrue(result.contains("\"uriWithDomain\":\"1210@test.dk\"")); //pool-test-org
		assertTrue(result.contains("\"uriWithDomain\":\"1230@test.dk\""), //test-org
				"Expects the result to include scheduling info from a sub organisation");
		assertFalse(result.contains("\"uriWithDomain\":\"1231@test.dk\""), //another-test-org
				"Expects the result to not include scheduling info from a different organisation");
	}

	@Test
	void testSchedulingInfoGet_WithUserRole_ReturnsSchedulingInfoInUserOrg() {
		var result = getClient()
				.path("scheduling-info")
				.queryParam("from-start-time", "2018-10-02T15:00:00 %2B0100")
				.queryParam("to-end-time", "3025-10-02T15:00:00 %2B0100")
				.request()
				.header("session-data", buildHeaderWithRole("dk:medcom:role:user"))
				.get(String.class);

		assertTrue(result.contains("\"uriWithDomain\":\"1210@test.dk\"")); //pool-test-org
		assertFalse(result.contains("\"uriWithDomain\":\"1230@test.dk\""), //test-org
				"Expects the result to not include scheduling info from a sub organisation");
		assertFalse(result.contains("\"uriWithDomain\":\"1231@test.dk\""), //another-test-org
				"Expects the result to not include scheduling info from a different organisation");
	}


	@Test
	public void testReserveSchedulingInformation_DefaultValues() throws ApiException {
		var apiClient = new ApiClient()
				.setBasePath(String.format("http://%s:%s/api", videoApi.getHost(), videoApiPort))
				.setOffsetDateTimeFormat(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss X"));

		var schedulingInfo = new VideoSchedulingInformationApi(apiClient);

		var result = schedulingInfo.schedulingInfoReserveGet(null,null,null,null,null,null,null,null,null, null);
		assertNotNull(result);
		assertNotNull(result.getReservationId());

		var reservationId = result.getReservationId();

		result = schedulingInfo.schedulingInfoReserveUuidGet(result.getReservationId());
		assertNotNull(result);
		assertEquals(reservationId, result.getReservationId());
	}

	@Test
	public void testReserveSchedulingInformation() throws ApiException {
		var apiClient = new ApiClient()
				.setBasePath(String.format("http://%s:%s/api", videoApi.getHost(), videoApiPort))
				.setOffsetDateTimeFormat(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss X"));

		var schedulingInfo = new VideoSchedulingInformationApi(apiClient);

		var result = schedulingInfo.schedulingInfoReserveGet(VmrType.LECTURE,null,null, VmrQuality.FULLHD,null,null,null,null,null, null);
		assertNotNull(result);
		assertNotNull(result.getReservationId());

		var reservationId = result.getReservationId();

		result = schedulingInfo.schedulingInfoReserveUuidGet(result.getReservationId());
		assertNotNull(result);
		assertEquals(reservationId, result.getReservationId());
	}

	@Test
	public void testUseReservedSchedulingInfo() throws ApiException {
		var apiClient = new ApiClient()
				.setBasePath(String.format("http://%s:%s/api", videoApi.getHost(), videoApiPort))
				.setOffsetDateTimeFormat(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss X"));

		var videoMeetingApi = new VideoMeetingsApi(apiClient);
		var schedulingInfoApi = new VideoSchedulingInformationApi(apiClient);

		var schedulingInfo = schedulingInfoApi.schedulingInfoReserveGet(null,null,null,null,null,null,null,null,null, null);
		assertNotNull(schedulingInfo);
		var reservationId = schedulingInfo.getReservationId();

		var createMeeting = new CreateMeeting();
		createMeeting.setDescription("This is a description");
		createMeeting.setStartTime(OffsetDateTime.now());
		createMeeting.setEndTime(OffsetDateTime.now().plusHours(2));
		createMeeting.setSubject("This is a subject!");
		createMeeting.setSchedulingInfoReservationId(schedulingInfo.getReservationId());

		var result = videoMeetingApi.meetingsPost(createMeeting);
		assertNotNull(result);

		schedulingInfo = schedulingInfoApi.schedulingInfoUuidGet(result.getUuid());
		assertNotNull(schedulingInfo);
		assertEquals(reservationId, schedulingInfo.getReservationId());
	}

	@Test
	public void testCreateMeetingRejectsReservedSchedulingInfoWithDifferentPinLengthsAndRollsBack() throws ApiException, SQLException {
		// given
		var videoMeetingApi = new VideoMeetingsApi(schedulingInfoApi.getApiClient());
		var reservationId = UUID.fromString("2facfd44-058c-4c48-bf1a-ae92e16d6166");
		var externalId = UUID.randomUUID().toString();
		var label = UUID.randomUUID().toString();
		var infoKey = UUID.randomUUID().toString();

		var createMeeting = new CreateMeeting()
				.subject("This is a subject!")
				.startTime(OffsetDateTime.now())
				.endTime(OffsetDateTime.now().plusHours(2))
				.schedulingInfoReservationId(reservationId)
				.externalId(externalId)
				.labels(List.of(label))
				.additionalInformation(List.of(new AdditionalInformationType().key(infoKey).value("value")));

		// when
		var expectedException = assertThrows(ApiException.class, () -> videoMeetingApi.meetingsPost(createMeeting));

		// then
		assertEquals(400, expectedException.getCode());
		assertTrue(expectedException.getResponseBody().contains("\"errorCode\":130,"));
		assertTrue(expectedException.getResponseBody().contains("\"errorText\":\"Invalid PIN: Guest PIN must be blank, or the same number of digits as the Host PIN\""));

		verifyRowDoesNotExistInDatabase("SELECT 1 FROM meetings WHERE external_id = ?", externalId);
		verifyRowDoesNotExistInDatabase("SELECT 1 FROM meeting_labels WHERE label = ?", label);
		verifyRowDoesNotExistInDatabase("SELECT 1 FROM meeting_additional_info WHERE info_key = ?", infoKey);

		var schedulingInfo = schedulingInfoApi.schedulingInfoReserveUuidGet(reservationId);
		assertNotNull(schedulingInfo);
		assertEquals(reservationId, schedulingInfo.getReservationId());
		assertNull(schedulingInfo.getMeetingDetails());
	}

	@Test
	public void createSchedulingInfo() throws ApiException {
		CreateSchedulingInfo createSchedulingInfo = new CreateSchedulingInfo();
		createSchedulingInfo.setSchedulingTemplateId(1L);
		createSchedulingInfo.setOrganizationId("company 1");
		var createdSchedulingInfo = schedulingInfoApi.schedulingInfoPost(createSchedulingInfo);

		assertNotNull(createdSchedulingInfo);
		assertEquals("custom_portal_guest", createdSchedulingInfo.getCustomPortalGuest());
		assertEquals("custom_portal_host", createdSchedulingInfo.getCustomPortalHost());
		assertEquals("return_url", createdSchedulingInfo.getReturnUrl());

		var readSchedulingInfo = schedulingInfoApi.schedulingInfoUuidGet(createdSchedulingInfo.getUuid());
		assertNotNull(readSchedulingInfo);
		assertEquals("custom_portal_guest", createdSchedulingInfo.getCustomPortalGuest());
		assertEquals("custom_portal_host", createdSchedulingInfo.getCustomPortalHost());
		assertEquals("return_url", createdSchedulingInfo.getReturnUrl());
	}

    @Test
    void testTimestampFormat() throws JSONException {
        // POST
        var inputPost = """
                {
                  "organizationId": "company 1",
                  "schedulingTemplateId": "1"
                }""";

        String postResult;
        try(var client = ClientBuilder.newClient()) {
            postResult = client.target(UriBuilder.fromPath(String.format("http://%s:%s/api", videoApi.getHost(), videoApiPort)))
                    .path("scheduling-info")
                    .request()
                    .post(Entity.json(inputPost), String.class);
        }
        var postResultJson = new JSONObject(postResult);
        assertThat(postResultJson.getString("createdTime")).matches("^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2} \\+0000$");

        // PUT
        var inputPut = """
                {
                  "provisionStatus": "AWAITS_PROVISION"
                }""";

        String putResult;
        try(var client = ClientBuilder.newClient()) {
            putResult = client.target(UriBuilder.fromPath(String.format("http://%s:%s/api", videoApi.getHost(), videoApiPort)))
                    .path("scheduling-info")
                    .path(postResultJson.getString("uuid"))
                    .request()
                    .put(Entity.json(inputPut), String.class);
        }
        var putResultJson = new JSONObject(putResult);
        assertThat(putResultJson.getString("provisionTimestamp")).matches("^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2} \\+0000$");
        assertThat(putResultJson.getString("createdTime")).matches("^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2} \\+0000$");
        assertThat(putResultJson.getString("updatedTime")).matches("^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2} \\+0000$");
    }

	private String buildHeaderWithRole(String role) {
		var header = "{\"UserAttributes\": {\"organisation_id\": [\"pool-test-org\"],\"email\":[\"eva@klak.dk\"],\"userrole\":[\"%s\"]}}".formatted(role);
		return Base64.getEncoder().encodeToString(header.getBytes());
	}
}
