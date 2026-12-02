package dk.medcom.video.api.service.impl;

import dk.medcom.video.api.api.CreateMeetingDto;
import dk.medcom.video.api.api.CreateSchedulingInfoDto;
import dk.medcom.video.api.api.UpdateSchedulingInfoDto;
import dk.medcom.video.api.context.UserContext;
import dk.medcom.video.api.context.UserContextImpl;
import dk.medcom.video.api.context.UserContextService;
import dk.medcom.video.api.context.UserRole;
import dk.medcom.video.api.controller.exceptions.*;
import dk.medcom.video.api.dao.OrganisationRepository;
import dk.medcom.video.api.dao.SchedulingInfoRepository;
import dk.medcom.video.api.dao.SchedulingTemplateRepository;
import dk.medcom.video.api.dao.entity.*;
import dk.medcom.video.api.helper.TestDataHelper;
import dk.medcom.video.api.organisation.OrganisationServiceClientV2;
import dk.medcom.video.api.organisation.OrganisationStrategy;
import dk.medcom.video.api.organisation.OrganisationTreeServiceClient;
import dk.medcom.video.api.organisation.model.OrganisationSimple;
import dk.medcom.video.api.organisation.model.OrganisationTree;
import dk.medcom.video.api.service.*;
import dk.medcom.video.api.service.PortalLinkBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.*;

import static dk.medcom.video.api.helper.TestDataHelper.createMeetingUser;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.times;

public class SchedulingInfoServiceImplTest {
    private static final String OVERFLOW_POOL = "overflow";
    private SchedulingInfoRepository schedulingInfoRepository;
    private OrganisationRepository organizationRepository;
    private SchedulingTemplateRepository schedulingTemplateRepository;

    private UUID schedulingInfoUuid;

    private UUID reservationId;

    private MeetingUserService meetingUserService;
    private SchedulingTemplateServiceImpl schedulingTemplateService;

    private static final String NON_POOL_ORG = "nonPoolOrg";
    private static final String POOL_ORG = "poolOrg";
    private static final String POLICY_MANAGED_ORG = "policyManagedOrg";

    private static final long SCHEDULING_TEMPLATE_ID = 1L;
    private static final long SCHEDULING_TEMPLATE_ID_OTHER_ORG = 2L;

    private SchedulingTemplate schedulingTemplateIdOne;
    private SchedulingStatusServiceImpl schedulingStatusService;
    private OrganisationStrategy organisationStrategy;
    private UserContextService userContextService;
    private OrganisationTreeServiceClient organisationTreeServiceClient;
    private AuditService auditService;
    private SchedulingInfoEventPublisher schedulingInfoEventPublisher;
    private PoolFinderService poolFinderService;
    private OrganisationServiceClientV2 organisationServiceClientV2;
    private PortalLinkBuilder videoPortalParser;

    @BeforeEach
    public void setupMocks() throws RessourceNotFoundException, PermissionDeniedException {
        auditService = Mockito.mock(AuditService.class);

        organisationTreeServiceClient = Mockito.mock(OrganisationTreeServiceClient.class);
        reservationId = UUID.randomUUID();

        schedulingTemplateIdOne = createSchedulingTemplate(SCHEDULING_TEMPLATE_ID);

        schedulingInfoUuid = UUID.randomUUID();
        SchedulingInfo schedulingInfo = createSchedulingInfo();
        
        schedulingInfoRepository = Mockito.mock(SchedulingInfoRepository.class);
        Mockito.when(schedulingInfoRepository.findOneByUuid(schedulingInfoUuid.toString())).thenReturn(schedulingInfo);
        Mockito.when(schedulingInfoRepository.save(Mockito.any(SchedulingInfo.class))).then(i -> i.getArgument(0));
        Mockito.when(schedulingInfoRepository.findOneByReservationId(reservationId.toString())).thenReturn(schedulingInfo);

        Mockito.when(schedulingInfoRepository.findById(Mockito.eq(123L))).thenReturn(Optional.of(schedulingInfo));
        meetingUserService = Mockito.mock(MeetingUserService.class);

        organizationRepository = Mockito.mock(OrganisationRepository.class);
        Mockito.when(organizationRepository.findByOrganisationId(NON_POOL_ORG)).thenReturn(createNonPoolOrganisation());
        Mockito.when(organizationRepository.findById(createNonPoolOrganisation().getId())).thenReturn(Optional.of(createNonPoolOrganisation()));
        Mockito.when(organizationRepository.findByOrganisationId(POOL_ORG)).thenReturn(createOrganisation());
        Mockito.when(organizationRepository.findById(createOrganisation().getId())).thenReturn(Optional.of(createOrganisation()));
        Mockito.when(organizationRepository.findByOrganisationId(OVERFLOW_POOL)).thenReturn(createOverflowPool());

        schedulingTemplateService = Mockito.mock(SchedulingTemplateServiceImpl.class);
        Mockito.when(schedulingTemplateService.getSchedulingTemplateFromOrganisationAndId(SCHEDULING_TEMPLATE_ID)).thenReturn(schedulingTemplateIdOne);

        schedulingTemplateRepository = Mockito.mock(SchedulingTemplateRepository.class);
        Mockito.when(schedulingTemplateRepository.findById(SCHEDULING_TEMPLATE_ID)).thenReturn(Optional.of(schedulingTemplateIdOne));
        Mockito.when(schedulingTemplateRepository.findById(SCHEDULING_TEMPLATE_ID_OTHER_ORG)).thenReturn(Optional.of(createSchedulingTemplateOtherOrg()));

        schedulingStatusService = Mockito.mock(SchedulingStatusServiceImpl.class);

        organisationStrategy = Mockito.mock(OrganisationStrategy.class);
        Mockito.when(organisationStrategy.findOrganisationByCode(NON_POOL_ORG)).thenReturn(createNonPoolStrategyOrganisation());
        Mockito.when(organisationStrategy.findOrganisationByCode(POOL_ORG)).thenReturn(createStrategyOrganisation());

        userContextService = Mockito.mock(UserContextService.class);

        schedulingInfoEventPublisher = Mockito.mock(SchedulingInfoEventPublisher.class);

        poolFinderService = Mockito.mock(PoolFinderService.class);

        organisationServiceClientV2 = Mockito.mock(OrganisationServiceClientV2.class);

        videoPortalParser = new PortalLinkBuilder("http://citizen_portal/?conference=__uri-with-domain__&pin=__pin__&start_dato=__start-date__&muteMicrophone=__microphone__&join=1");
    }

    @Test
    public void testUpdateSchedulingInfoNotFound() {
        SchedulingInfoServiceImpl schedulingInfoService = new SchedulingInfoServiceImpl(schedulingInfoRepository,
                null,
                null,
                null,
                null,
                organizationRepository,
                null,
                userContextService,
                "overflow",
                organisationTreeServiceClient,
                auditService,
                new CustomUriValidatorImpl(),
                schedulingInfoEventPublisher,
                null,
                null,
                organisationServiceClientV2,
                videoPortalParser);

        assertThrows(RessourceNotFoundException.class, () -> schedulingInfoService.updateSchedulingInfo(UUID.randomUUID().toString(), new Date(), 12345L, 2341L, "call-type"));
    }

    @Test
    public void testUpdateSchedulingInfo() throws RessourceNotFoundException, PermissionDeniedException {
        Calendar calendar = Calendar.getInstance();
        calendar.set(2019, Calendar.OCTOBER, 10, 9, 0, 0);
        Date startTime = calendar.getTime();
        calendar.add(Calendar.MINUTE, -10);
        Date calculatedStartTime = calendar.getTime();

        var hostPin = 1234L;
        var guestPin = 4321L;
        var callType = "call-type";

        SchedulingInfo expectedSchedulingInfo = createSchedulingInfo();
        expectedSchedulingInfo.setvMRStartTime(calculatedStartTime);

        var userContext = new UserContextImpl("test-org", "test@test.dk", List.of(UserRole.PROVISIONER, UserRole.USER), null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);
        Mockito.when(schedulingInfoRepository.save(Mockito.any(SchedulingInfo.class))).thenReturn(expectedSchedulingInfo);

        SchedulingInfoServiceImpl schedulingInfoService = new SchedulingInfoServiceImpl(schedulingInfoRepository,
                null,
                null,
                null,
                meetingUserService,
                organizationRepository,
                null,
                userContextService,
                "overflow",
                organisationTreeServiceClient,
                auditService,
                new CustomUriValidatorImpl(),
                schedulingInfoEventPublisher,
                null,
                null,
                organisationServiceClientV2,
                videoPortalParser);

        SchedulingInfo schedulingInfo = schedulingInfoService.updateSchedulingInfo(schedulingInfoUuid.toString(), startTime, hostPin, guestPin, callType);

        assertNotNull(schedulingInfo);
        assertEquals(calculatedStartTime, schedulingInfo.getvMRStartTime());

        ArgumentCaptor<SchedulingInfo> schedulingInfoServiceArgumentCaptor = ArgumentCaptor.forClass(SchedulingInfo.class);
        Mockito.verify(schedulingInfoRepository, times(1)).save(schedulingInfoServiceArgumentCaptor.capture());
        SchedulingInfo capturedSchedulingInfo = schedulingInfoServiceArgumentCaptor.getValue();

        assertEquals(calculatedStartTime, capturedSchedulingInfo.getvMRStartTime());
        assertEquals("http://citizen_portal/?conference=uri-with-domain&pin=&start_dato=2019-10-10T09:00:00&join=1", capturedSchedulingInfo.getPortalLink());
        assertEquals(hostPin, capturedSchedulingInfo.getHostPin().longValue());
        assertEquals(guestPin, capturedSchedulingInfo.getGuestPin().longValue());
        assertEquals(callType, capturedSchedulingInfo.getCallType());

        Mockito.verify(auditService, times(1)).auditSchedulingInformation(expectedSchedulingInfo, "update");
    }

    @Test
    public void testUpdateSchedulingInfoNullPinCallType() throws RessourceNotFoundException, PermissionDeniedException {
        Calendar calendar = Calendar.getInstance();
        calendar.set(2019, Calendar.OCTOBER, 10, 9, 0, 0);
        Date startTime = calendar.getTime();
        calendar.add(Calendar.MINUTE, -10);
        Date calculatedStartTime = calendar.getTime();

        SchedulingInfo expectedSchedulingInfo = createSchedulingInfo();
        expectedSchedulingInfo.setvMRStartTime(calculatedStartTime);

        var userContext = new UserContextImpl("test-org", "test@test.dk", List.of(UserRole.PROVISIONER, UserRole.USER), null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);
        Mockito.when(schedulingInfoRepository.save(Mockito.any(SchedulingInfo.class))).thenReturn(expectedSchedulingInfo);

        SchedulingInfoServiceImpl schedulingInfoService = new SchedulingInfoServiceImpl(
                schedulingInfoRepository,
                null,
                null,
                null,
                meetingUserService,
                organizationRepository,
                null,
                userContextService,
                "overflow",
                organisationTreeServiceClient,
                auditService,
                new CustomUriValidatorImpl(),
                schedulingInfoEventPublisher,
                null,
                null,
                organisationServiceClientV2,
                videoPortalParser);

        SchedulingInfo schedulingInfo = schedulingInfoService.updateSchedulingInfo(schedulingInfoUuid.toString(), startTime, null, null, null);

        assertNotNull(schedulingInfo);
        assertEquals(calculatedStartTime, schedulingInfo.getvMRStartTime());

        ArgumentCaptor<SchedulingInfo> schedulingInfoServiceArgumentCaptor = ArgumentCaptor.forClass(SchedulingInfo.class);
        Mockito.verify(schedulingInfoRepository, times(1)).save(schedulingInfoServiceArgumentCaptor.capture());
        SchedulingInfo capturedSchedulingInfo = schedulingInfoServiceArgumentCaptor.getValue();

        assertEquals(calculatedStartTime, capturedSchedulingInfo.getvMRStartTime());
        assertEquals("http://citizen_portal/?conference=uri-with-domain&pin=&start_dato=2019-10-10T09:00:00&join=1", capturedSchedulingInfo.getPortalLink());
        assertNull(capturedSchedulingInfo.getHostPin());
        assertNull(capturedSchedulingInfo.getGuestPin());
        assertNull(capturedSchedulingInfo.getCallType());

        Mockito.verify(auditService, times(1)).auditSchedulingInformation(expectedSchedulingInfo, "update");
    }

    @Test
    public void testUpdateSchedulingInfoDeProvision() throws RessourceNotFoundException, PermissionDeniedException {
        Calendar calendar = Calendar.getInstance();
        calendar.set(2019, Calendar.OCTOBER, 10, 9, 0, 0);
        calendar.add(Calendar.MINUTE, -10);
        Date calculatedStartTime = calendar.getTime();

        SchedulingInfo expectedSchedulingInfo = createSchedulingInfo();
        expectedSchedulingInfo.setvMRStartTime(calculatedStartTime);

        var userContext = new UserContextImpl("test-org", "test@test.dk", List.of(UserRole.PROVISIONER, UserRole.USER), null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);
        Mockito.when(schedulingInfoRepository.save(Mockito.any(SchedulingInfo.class))).thenReturn(expectedSchedulingInfo);

        SchedulingInfoServiceImpl schedulingInfoService = new SchedulingInfoServiceImpl(
                schedulingInfoRepository,
                null,
                null,
                schedulingStatusService,
                meetingUserService,
                organizationRepository,
                null,
                userContextService,
                "overflow",
                organisationTreeServiceClient,
                auditService,
                new CustomUriValidatorImpl(),
                schedulingInfoEventPublisher,
                null,
                null,
                organisationServiceClientV2,
                videoPortalParser);

        UpdateSchedulingInfoDto input = new UpdateSchedulingInfoDto();
        input.setProvisionStatus(ProvisionStatus.DEPROVISION_OK);
        input.setProvisionStatusDescription("OK");
        input.setProvisionVmrId("vmr");

        SchedulingInfo schedulingInfo = schedulingInfoService.updateSchedulingInfo(schedulingInfoUuid.toString(), input);

        assertNotNull(schedulingInfo);
        assertEquals(calculatedStartTime, schedulingInfo.getvMRStartTime());

        ArgumentCaptor<SchedulingInfo> schedulingInfoServiceArgumentCaptor = ArgumentCaptor.forClass(SchedulingInfo.class);
        Mockito.verify(schedulingInfoRepository, times(1)).save(schedulingInfoServiceArgumentCaptor.capture());
        SchedulingInfo capturedSchedulingInfo = schedulingInfoServiceArgumentCaptor.getValue();

        assertNull(capturedSchedulingInfo.getUriWithoutDomain());
        assertNull(capturedSchedulingInfo.getUriDomain());
        Mockito.verify(auditService, times(1)).auditSchedulingInformation(expectedSchedulingInfo, "update");
    }

    @Test
    public void testUpdateSchedulingInfoProvisionedOk() throws RessourceNotFoundException, PermissionDeniedException {
        Calendar calendar = Calendar.getInstance();
        calendar.set(2019, Calendar.OCTOBER, 10, 9, 0, 0);
        calendar.add(Calendar.MINUTE, -10);
        Date calculatedStartTime = calendar.getTime();

        SchedulingInfo expectedSchedulingInfo = createSchedulingInfo();
        expectedSchedulingInfo.setvMRStartTime(calculatedStartTime);

        var userContext = new UserContextImpl("test-org", "test@test.dk", List.of(UserRole.PROVISIONER, UserRole.USER), null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);
        Mockito.when(schedulingInfoRepository.save(Mockito.any(SchedulingInfo.class))).thenReturn(expectedSchedulingInfo);

        SchedulingInfoServiceImpl schedulingInfoService = new SchedulingInfoServiceImpl(
                schedulingInfoRepository,
                null,
                null,
                schedulingStatusService,
                meetingUserService,
                organizationRepository,
                null,
                userContextService,
                "overflow",
                organisationTreeServiceClient,
                auditService,
                new CustomUriValidatorImpl(),
                schedulingInfoEventPublisher,
                null,
                null,
                organisationServiceClientV2,
                videoPortalParser);

        UpdateSchedulingInfoDto input = new UpdateSchedulingInfoDto();
        input.setProvisionStatus(ProvisionStatus.PROVISIONED_OK);
        input.setProvisionStatusDescription("OK");
        input.setProvisionVmrId("vmr");

        SchedulingInfo schedulingInfo = schedulingInfoService.updateSchedulingInfo(schedulingInfoUuid.toString(), input);

        assertNotNull(schedulingInfo);
        assertEquals(calculatedStartTime, schedulingInfo.getvMRStartTime());

        ArgumentCaptor<SchedulingInfo> schedulingInfoServiceArgumentCaptor = ArgumentCaptor.forClass(SchedulingInfo.class);
        Mockito.verify(schedulingInfoRepository, times(1)).save(schedulingInfoServiceArgumentCaptor.capture());
        SchedulingInfo capturedSchedulingInfo = schedulingInfoServiceArgumentCaptor.getValue();

        assertNotNull(capturedSchedulingInfo.getUriWithoutDomain());
        assertNotNull(capturedSchedulingInfo.getUriDomain());
        Mockito.verify(auditService, times(1)).auditSchedulingInformation(expectedSchedulingInfo, "update");
    }

    @Test
    public void testCreateSchedulingInfoServiceRejectsDifferentPinLengthsForNewSchedulingInfo() throws Exception {
        // given
        Meeting meeting = new Meeting();
        CreateMeetingDto createMeetingDto = new CreateMeetingDto();
        createMeetingDto.setSchedulingTemplateId(SCHEDULING_TEMPLATE_ID);
        createMeetingDto.setHostPin(12345);
        createMeetingDto.setGuestPin(1234);

        // when
        var error = assertThrows(NotValidDataException.class, () -> createSchedulingInfoService().createSchedulingInfo(meeting, createMeetingDto));

        // then
        assertEquals(NotValidDataErrors.INVALID_PIN_LENGTH.getErrorCode(), error.getErrorCode());
        assertEquals("Invalid PIN: Guest PIN must be blank, or the same number of digits as the Host PIN", error.getErrorText());
        Mockito.verify(schedulingInfoRepository, Mockito.never()).save(Mockito.any());
        Mockito.verifyNoInteractions(schedulingInfoEventPublisher);
    }

    @Test
    public void testCreateSchedulingInfoServiceRejectsDifferentPinLengthsForExistingSchedulingInfo() {

        // given
        SchedulingInfo schedulingInfo = new SchedulingInfo();
        schedulingInfo.setHostPin(12345L);
        schedulingInfo.setGuestPin(1234L);

        // when
        var error = assertThrows(NotValidDataException.class, () -> createSchedulingInfoService().attachMeetingToSchedulingInfo(new Meeting(), schedulingInfo, false));

        // then
        assertEquals(NotValidDataErrors.INVALID_PIN_LENGTH.getErrorCode(), error.getErrorCode());
        assertEquals("Invalid PIN: Guest PIN must be blank, or the same number of digits as the Host PIN", error.getErrorText());
        Mockito.verify(schedulingInfoRepository, Mockito.never()).save(Mockito.any());
        Mockito.verifyNoInteractions(schedulingInfoEventPublisher);
    }

    @Test
    public void testCreateSchedulingInfoPooling() throws NotValidDataException, PermissionDeniedException, NotAcceptableException {
        Calendar calendar = Calendar.getInstance();
        calendar.set(2019, Calendar.OCTOBER, 10, 9, 0, 0);
        calendar.add(Calendar.MINUTE, -10);
        Date calculatedStartTime = calendar.getTime();

        SchedulingInfo expectedSchedulingInfo = createSchedulingInfo();
        expectedSchedulingInfo.setvMRStartTime(calculatedStartTime);

        Mockito.when(schedulingInfoRepository.save(Mockito.any(SchedulingInfo.class))).thenReturn(expectedSchedulingInfo);

        SchedulingInfoServiceImpl schedulingInfoService = createSchedulingInfoService();

        CreateSchedulingInfoDto input = new CreateSchedulingInfoDto();
        input.setOrganizationId(POOL_ORG);
        input.setSchedulingTemplateId(SCHEDULING_TEMPLATE_ID);
        SchedulingInfo schedulingInfo = schedulingInfoService.createSchedulingInfo(input);

        assertNotNull(schedulingInfo);
        assertEquals(calculatedStartTime, schedulingInfo.getvMRStartTime());

        ArgumentCaptor<SchedulingInfo> schedulingInfoServiceArgumentCaptor = ArgumentCaptor.forClass(SchedulingInfo.class);
        Mockito.verify(schedulingInfoRepository, times(1)).save(schedulingInfoServiceArgumentCaptor.capture());
        SchedulingInfo capturedSchedulingInfo = schedulingInfoServiceArgumentCaptor.getValue();

        assertNull(capturedSchedulingInfo.getvMRStartTime());
        assertEquals("some theme", capturedSchedulingInfo.getIvrTheme());
        assertNull(capturedSchedulingInfo.getPortalLink());
        assertEquals(createOrganisation().getId(), capturedSchedulingInfo.getOrganisation().getId());
        assertNull(capturedSchedulingInfo.getProvisionVMRId());
//        assertEquals("", capturedSchedulingInfo.getProvisionTimestamp());
        assertNull(capturedSchedulingInfo.getProvisionTimestamp());
        assertEquals("Pooled awaiting provisioning.", capturedSchedulingInfo.getProvisionStatusDescription());
        assertEquals(ProvisionStatus.AWAITS_PROVISION, capturedSchedulingInfo.getProvisionStatus());
        assertEquals(1, capturedSchedulingInfo.getSchedulingTemplate().getId().intValue());
        assertNotNull(capturedSchedulingInfo.getUriWithoutDomain());
        assertEquals(schedulingTemplateIdOne.getUriPrefix() + capturedSchedulingInfo.getUriWithoutDomain() + '@' + schedulingTemplateIdOne.getUriDomain(), capturedSchedulingInfo.getUriWithDomain());
        assertNotNull(capturedSchedulingInfo.getUriWithDomain());
        assertEquals(schedulingTemplateIdOne.getUriDomain(), capturedSchedulingInfo.getUriDomain());
        assertTrue(capturedSchedulingInfo.getEndMeetingOnEndTime());
        assertEquals(10, capturedSchedulingInfo.getMaxParticipants());
        assertEquals(10, capturedSchedulingInfo.getVMRAvailableBefore());
        assertNotNull(capturedSchedulingInfo.getGuestPin());
        assertNotNull(capturedSchedulingInfo.getHostPin());
        assertEquals(schedulingTemplateIdOne.getCustomPortalGuest(), capturedSchedulingInfo.getCustomPortalGuest());
        assertEquals(schedulingTemplateIdOne.getCustomPortalHost(), capturedSchedulingInfo.getCustomPortalHost());
        assertEquals(schedulingTemplateIdOne.getReturnUrl(), capturedSchedulingInfo.getReturnUrl());
        assertEquals(DirectMedia.best_effort, capturedSchedulingInfo.getDirectMedia());
        assertTrue(capturedSchedulingInfo.isNewProvisioner());

        Mockito.verify(schedulingInfoEventPublisher, times(1)).publishEvent(Mockito.any(), Mockito.eq(true), Mockito.eq(false));
    }

    @Test
    public void testCreateSchedulingInfoMeeting() throws PermissionDeniedException, NotAcceptableException, NotValidDataException {
        Calendar calendar = Calendar.getInstance();
        calendar.set(2019, Calendar.OCTOBER, 10, 9, 0, 0);
        calendar.add(Calendar.MINUTE, -10);
        Date calculatedStartTime = calendar.getTime();

        SchedulingInfo expectedSchedulingInfo = createSchedulingInfo();
        expectedSchedulingInfo.setvMRStartTime(calculatedStartTime);

        Mockito.when(schedulingInfoRepository.save(Mockito.any(SchedulingInfo.class))).thenReturn(expectedSchedulingInfo);

        SchedulingInfoServiceImpl schedulingInfoService = createSchedulingInfoService();

        Meeting meeting = new Meeting();
        meeting.setStartTime(new Date());
        meeting.setOrganisation(new Organisation());

        CreateMeetingDto createMeetingDto = new CreateMeetingDto();
        createMeetingDto.setSchedulingTemplateId(SCHEDULING_TEMPLATE_ID);
        SchedulingInfo schedulingInfo = schedulingInfoService.createSchedulingInfo(meeting, createMeetingDto);

        assertNotNull(schedulingInfo);
        assertEquals(calculatedStartTime, schedulingInfo.getvMRStartTime());

        ArgumentCaptor<SchedulingInfo> schedulingInfoServiceArgumentCaptor = ArgumentCaptor.forClass(SchedulingInfo.class);
        Mockito.verify(schedulingInfoRepository, times(1)).save(schedulingInfoServiceArgumentCaptor.capture());
        SchedulingInfo capturedSchedulingInfo = schedulingInfoServiceArgumentCaptor.getValue();

        assertTrue(capturedSchedulingInfo.getHostPin() > 0, "Host pin should be greater than 0.");
        assertTrue(capturedSchedulingInfo.getGuestPin() > 0, "Guest pin should be greater than 0.");
        assertNotNull(capturedSchedulingInfo.getUriWithoutDomain());

        assertEquals(schedulingTemplateIdOne.getUriPrefix() + capturedSchedulingInfo.getUriWithoutDomain() + '@' + schedulingTemplateIdOne.getUriDomain(), capturedSchedulingInfo.getUriWithDomain());
        assertEquals(schedulingTemplateIdOne.getUriDomain(), capturedSchedulingInfo.getUriDomain());
        assertEquals(VmrType.conference, capturedSchedulingInfo.getVmrType());
        assertEquals(ViewType.one_main_seven_pips, capturedSchedulingInfo.getHostView());
        assertEquals(ViewType.two_mains_twentyone_pips, capturedSchedulingInfo.getGuestView());
        assertEquals(VmrQuality.fullhd, capturedSchedulingInfo.getVmrQuality());
        assertTrue(capturedSchedulingInfo.getEnableOverlayText());
        assertTrue(capturedSchedulingInfo.getGuestsCanPresent());
        assertTrue(capturedSchedulingInfo.getForcePresenterIntoMain());
        assertFalse(capturedSchedulingInfo.getForceEncryption());
        assertFalse(capturedSchedulingInfo.getMuteAllGuests());
        assertEquals(schedulingTemplateIdOne.getCustomPortalGuest(), capturedSchedulingInfo.getCustomPortalGuest());
        assertEquals(schedulingTemplateIdOne.getCustomPortalHost(), capturedSchedulingInfo.getCustomPortalHost());
        assertEquals(schedulingTemplateIdOne.getReturnUrl(), capturedSchedulingInfo.getReturnUrl());
        assertEquals(schedulingTemplateIdOne.getDirectMedia(), capturedSchedulingInfo.getDirectMedia());
        assertTrue(capturedSchedulingInfo.isNewProvisioner());
        assertEquals(schedulingTemplateIdOne.getCallType(), capturedSchedulingInfo.getCallType());
        assertFalse(capturedSchedulingInfo.isPolicyManaged());
        assertEquals(ProvisionStatus.AWAITS_PROVISION, capturedSchedulingInfo.getProvisionStatus());
    }

    @Test
    public void testCreateSchedulingInfoMeetingPolicyManaged() throws PermissionDeniedException, NotAcceptableException, NotValidDataException {
        SchedulingInfoServiceImpl schedulingInfoService = createSchedulingInfoService();

        Organisation organisation = new Organisation();
        organisation.setOrganisationId(POLICY_MANAGED_ORG);
        Mockito.when(organisationServiceClientV2.getOrganisationByCode(POLICY_MANAGED_ORG)).thenReturn(createPolicyManagedStrategyOrganisation());
        Mockito.when(meetingUserService.getOrCreateCurrentMeetingUser()).thenReturn(createMeetingUser(organisation));

        Meeting meeting = new Meeting();
        meeting.setStartTime(new Date());
        meeting.setEndTime(new Date());
        meeting.setOrganisation(organisation);

        CreateMeetingDto createMeetingDto = new CreateMeetingDto();
        createMeetingDto.setSchedulingTemplateId(SCHEDULING_TEMPLATE_ID);
        schedulingInfoService.createSchedulingInfo(meeting, createMeetingDto);

        ArgumentCaptor<SchedulingInfo> schedulingInfoServiceArgumentCaptor = ArgumentCaptor.forClass(SchedulingInfo.class);
        Mockito.verify(schedulingInfoRepository, times(1)).save(schedulingInfoServiceArgumentCaptor.capture());
        SchedulingInfo capturedSchedulingInfo = schedulingInfoServiceArgumentCaptor.getValue();

        assertTrue(capturedSchedulingInfo.isPolicyManaged());
        assertEquals(ProvisionStatus.PROVISIONED_OK, capturedSchedulingInfo.getProvisionStatus());
        Mockito.verify(schedulingInfoEventPublisher, times(1)).publishEvent(Mockito.any(), Mockito.eq(true), Mockito.eq(true));
    }

    @Test
    public void testCreateSchedulingInfoMeetingBreakoutRoomsFromTemplateDefault() throws PermissionDeniedException, NotAcceptableException, NotValidDataException {
        schedulingTemplateIdOne.setBreakoutRooms(true);

        SchedulingInfo expectedSchedulingInfo = createSchedulingInfo();
        Mockito.when(schedulingInfoRepository.save(Mockito.any(SchedulingInfo.class))).thenReturn(expectedSchedulingInfo);

        SchedulingInfoServiceImpl schedulingInfoService = createSchedulingInfoService();

        Meeting meeting = new Meeting();
        meeting.setStartTime(new Date());
        meeting.setOrganisation(new Organisation());

        CreateMeetingDto createMeetingDto = new CreateMeetingDto();
        createMeetingDto.setSchedulingTemplateId(SCHEDULING_TEMPLATE_ID);
        schedulingInfoService.createSchedulingInfo(meeting, createMeetingDto);

        ArgumentCaptor<SchedulingInfo> schedulingInfoServiceArgumentCaptor = ArgumentCaptor.forClass(SchedulingInfo.class);
        Mockito.verify(schedulingInfoRepository, times(1)).save(schedulingInfoServiceArgumentCaptor.capture());
        SchedulingInfo capturedSchedulingInfo = schedulingInfoServiceArgumentCaptor.getValue();

        assertTrue(capturedSchedulingInfo.getBreakoutRooms());
    }

    @Test
    public void testCreateSchedulingInfoMeetingCustomUriWithDomainPinAndCallType() throws PermissionDeniedException, NotAcceptableException, NotValidDataException {
        Calendar calendar = Calendar.getInstance();
        calendar.set(2019, Calendar.OCTOBER, 10, 9, 0, 0);
        calendar.add(Calendar.MINUTE, -10);
        Date calculatedStartTime = calendar.getTime();

        SchedulingInfo expectedSchedulingInfo = createSchedulingInfo();
        expectedSchedulingInfo.setvMRStartTime(calculatedStartTime);

        Mockito.when(schedulingInfoRepository.save(Mockito.any(SchedulingInfo.class))).thenReturn(expectedSchedulingInfo);

        var customUriValidator = Mockito.mock(CustomUriValidator.class);

        SchedulingInfoServiceImpl schedulingInfoService = createSchedulingInfoService(customUriValidator);

        Meeting meeting = new Meeting();
        meeting.setStartTime(new Date());
        meeting.setOrganisation(new Organisation());

        CreateMeetingDto createMeetingDto = new CreateMeetingDto();
        createMeetingDto.setUriWithoutDomain("573489");
        createMeetingDto.setHostPin(1234);
        createMeetingDto.setGuestPin(4321);
        createMeetingDto.setCallType("this-call-type");
        createMeetingDto.setSchedulingTemplateId(SCHEDULING_TEMPLATE_ID);
        SchedulingInfo schedulingInfo = schedulingInfoService.createSchedulingInfo(meeting, createMeetingDto);

        assertNotNull(schedulingInfo);
        assertEquals(calculatedStartTime, schedulingInfo.getvMRStartTime());

        ArgumentCaptor<SchedulingInfo> schedulingInfoServiceArgumentCaptor = ArgumentCaptor.forClass(SchedulingInfo.class);
        Mockito.verify(schedulingInfoRepository, times(1)).save(schedulingInfoServiceArgumentCaptor.capture());
        SchedulingInfo capturedSchedulingInfo = schedulingInfoServiceArgumentCaptor.getValue();

        assertEquals(createMeetingDto.getHostPin().longValue(), capturedSchedulingInfo.getHostPin().longValue());
        assertEquals(createMeetingDto.getGuestPin().longValue(), capturedSchedulingInfo.getGuestPin().longValue());
        assertNotNull(capturedSchedulingInfo.getUriWithoutDomain());
        assertEquals(createMeetingDto.getCallType(), capturedSchedulingInfo.getCallType());

        assertEquals(capturedSchedulingInfo.getUriWithoutDomain() + '@' + schedulingTemplateIdOne.getUriDomain(), capturedSchedulingInfo.getUriWithDomain());
        assertEquals(schedulingTemplateIdOne.getUriDomain(), capturedSchedulingInfo.getUriDomain());
        assertEquals(VmrType.conference, capturedSchedulingInfo.getVmrType());
        assertEquals(ViewType.one_main_seven_pips, capturedSchedulingInfo.getHostView());
        assertEquals(ViewType.two_mains_twentyone_pips, capturedSchedulingInfo.getGuestView());
        assertEquals(VmrQuality.fullhd, capturedSchedulingInfo.getVmrQuality());
        assertTrue(capturedSchedulingInfo.getEnableOverlayText());
        assertTrue(capturedSchedulingInfo.getGuestsCanPresent());
        assertTrue(capturedSchedulingInfo.getForcePresenterIntoMain());
        assertFalse(capturedSchedulingInfo.getForceEncryption());
        assertFalse(capturedSchedulingInfo.getMuteAllGuests());
        assertTrue(capturedSchedulingInfo.isNewProvisioner());

        Mockito.verify(schedulingInfoRepository, times(1)).findOneByUriWithoutDomainAndUriDomain(createMeetingDto.getUriWithoutDomain(),schedulingTemplateIdOne.getUriDomain());
        Mockito.verify(customUriValidator, times(1)).validate(createMeetingDto.getUriWithoutDomain());
    }

    @Test
    public void testCreateSchedulingInfoMeetingCustomUriWithDomainAlreadyUsed() throws PermissionDeniedException, NotAcceptableException, NotValidDataException {
        Calendar calendar = Calendar.getInstance();
        calendar.set(2019, Calendar.OCTOBER, 10, 9, 0, 0);
        calendar.add(Calendar.MINUTE, -10);
        Date calculatedStartTime = calendar.getTime();

        SchedulingInfo expectedSchedulingInfo = createSchedulingInfo();
        expectedSchedulingInfo.setvMRStartTime(calculatedStartTime);

        Mockito.when(schedulingInfoRepository.save(Mockito.any(SchedulingInfo.class))).thenReturn(expectedSchedulingInfo);

        var customUriValidator = Mockito.mock(CustomUriValidator.class);

        SchedulingInfoServiceImpl schedulingInfoService = createSchedulingInfoService(customUriValidator);

        Meeting meeting = new Meeting();
        meeting.setStartTime(new Date());

        CreateMeetingDto createMeetingDto = new CreateMeetingDto();
        createMeetingDto.setUriWithoutDomain("573489");
        createMeetingDto.setSchedulingTemplateId(SCHEDULING_TEMPLATE_ID);

        Mockito.when(schedulingInfoRepository.findOneByUriWithoutDomainAndUriDomain(createMeetingDto.getUriWithoutDomain(), schedulingTemplateIdOne.getUriDomain())).thenReturn(new SchedulingInfo());

        try {
            schedulingInfoService.createSchedulingInfo(meeting, createMeetingDto);
            fail();
        }
        catch(NotValidDataException e) {
            assertEquals(90, e.getErrorCode());
        }

        Mockito.verify(schedulingInfoRepository, times(0)).save(Mockito.any());

        Mockito.verify(schedulingInfoRepository, times(1)).findOneByUriWithoutDomainAndUriDomain(createMeetingDto.getUriWithoutDomain(), schedulingTemplateIdOne.getUriDomain());
        Mockito.verify(customUriValidator, times(1)).validate(createMeetingDto.getUriWithoutDomain());
    }

    @Test
    public void testCreateSchedulingInfoMeetingCustomUriWithDomainValidationError() throws PermissionDeniedException, NotAcceptableException, NotValidDataException {
        Calendar calendar = Calendar.getInstance();
        calendar.set(2019, Calendar.OCTOBER, 10, 9, 0, 0);
        calendar.add(Calendar.MINUTE, -10);
        Date calculatedStartTime = calendar.getTime();

        SchedulingInfo expectedSchedulingInfo = createSchedulingInfo();
        expectedSchedulingInfo.setvMRStartTime(calculatedStartTime);

        Mockito.when(schedulingInfoRepository.save(Mockito.any(SchedulingInfo.class))).thenReturn(expectedSchedulingInfo);

        var customUriValidator = Mockito.mock(CustomUriValidator.class);

        SchedulingInfoServiceImpl schedulingInfoService = createSchedulingInfoService(customUriValidator);

        Meeting meeting = new Meeting();
        meeting.setStartTime(new Date());

        CreateMeetingDto createMeetingDto = new CreateMeetingDto();
        createMeetingDto.setUriWithoutDomain("573 489");
        createMeetingDto.setSchedulingTemplateId(SCHEDULING_TEMPLATE_ID);

        Mockito.doThrow(new NotValidDataException(NotValidDataErrors.URI_IS_INVALID)).when(customUriValidator).validate(createMeetingDto.getUriWithoutDomain());

        try {
            schedulingInfoService.createSchedulingInfo(meeting, createMeetingDto);
            fail();
        }
        catch(NotValidDataException e) {
            assertEquals(100, e.getErrorCode());
        }

        Mockito.verify(schedulingInfoRepository, times(0)).save(Mockito.any());
        Mockito.verify(schedulingInfoRepository, times(0)).findOneByUriWithoutDomainAndUriDomain(createMeetingDto.getUriWithoutDomain(), null);
        Mockito.verify(customUriValidator, times(1)).validate(createMeetingDto.getUriWithoutDomain());
    }

    @Test
    public void testCanNotCreateSchedulingInfoOnNonExistingSchedulingTemplate() {
        CreateSchedulingInfoDto input = new CreateSchedulingInfoDto();
        input.setOrganizationId(POOL_ORG);
        input.setSchedulingTemplateId(10L);

        SchedulingInfoServiceImpl schedulingInfoService = createSchedulingInfoService();

        assertThrows(NotValidDataException.class, () -> schedulingInfoService.createSchedulingInfo(input));
    }

    @Test
    public void testCanNotCreateSchedulingInfoOnSchedulingTemplateForOtherOrg() {
        CreateSchedulingInfoDto input = new CreateSchedulingInfoDto();
        input.setOrganizationId(POOL_ORG);
        input.setSchedulingTemplateId(SCHEDULING_TEMPLATE_ID_OTHER_ORG);

        SchedulingInfoServiceImpl schedulingInfoService = createSchedulingInfoService();

        assertThrows(NotValidDataException.class, () -> schedulingInfoService.createSchedulingInfo(input));
    }

    @Test
    public void testAttachMeetingToSchedulingInfo() throws PermissionDeniedException, NotValidDataException {
        var organisation = createOrganisation();
        Mockito.when(meetingUserService.getOrCreateCurrentMeetingUser()).thenReturn(createMeetingUser(organisation));

        var poolSchedulingInfo = new SchedulingInfo();
        poolSchedulingInfo.setId(123L);
        Mockito.when(poolFinderService.findPoolSubject(Mockito.argThat(x -> x.getOrganisationId().equalsIgnoreCase(POOL_ORG)), Mockito.any())).thenReturn(Optional.of(poolSchedulingInfo));

        Calendar calendar = Calendar.getInstance();
        calendar.set(2019, Calendar.OCTOBER, 7, 12, 0, 0);
        Date startTime = calendar.getTime();
        calendar.add(Calendar.MINUTE, -10);
        Date vmrStartTime = calendar.getTime();

        Meeting meeting = new Meeting();
        meeting.setStartTime(startTime);
        meeting.setId(1L);
        meeting.setUuid(UUID.randomUUID().toString());
        meeting.setOrganisation(createOrganisation());
        meeting.setMeetingUser(createMeetingUser(createOrganisation()));
        meeting.setEndTime(new Date());

        SchedulingInfoServiceImpl schedulingInfoService = createSchedulingInfoService();
        SchedulingInfo result = schedulingInfoService.attachMeetingToSchedulingInfo(meeting, null);

        assertNotNull(result);
        assertEquals("http://citizen_portal/?conference=uri-with-domain&pin=&start_dato=2019-10-07T12:00:00&join=1", result.getPortalLink());
        assertEquals(vmrStartTime, result.getvMRStartTime());
        assertFalse(result.getPoolOverflow());
        assertEquals(meeting.getOrganisation().getOrganisationId(), result.getOrganisation().getOrganisationId());
    }

    @Test
    public void testAttachMeetingToSchedulingInfoOverflowPool() throws PermissionDeniedException, NotValidDataException {
        Mockito.when(meetingUserService.getOrCreateCurrentMeetingUser()).thenReturn(createMeetingUser(createOrganisation()));

        UserContext userContext = new UserContextImpl(POOL_ORG, "test@test.dk", UserRole.ADMIN, null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);

        var schedulingInfo = new SchedulingInfo();
        schedulingInfo.setId(123L);

        Mockito.when(poolFinderService.findPoolSubject(Mockito.argThat(x -> x != null && x.getOrganisationId().equalsIgnoreCase(POOL_ORG)), Mockito.any())).thenReturn(Optional.empty());
        Mockito.when(poolFinderService.findPoolSubject(Mockito.argThat(x -> x != null && x.getOrganisationId().equalsIgnoreCase(OVERFLOW_POOL)), Mockito.any())).thenReturn(Optional.of(schedulingInfo));

        Calendar calendar = Calendar.getInstance();
        calendar.set(2019, Calendar.OCTOBER, 7, 12, 0, 0);
        Date startTime = calendar.getTime();
        calendar.add(Calendar.MINUTE, -10);
        Date vmrStartTime = calendar.getTime();

        Meeting meeting = new Meeting();
        meeting.setStartTime(startTime);
        meeting.setId(1L);
        meeting.setUuid(UUID.randomUUID().toString());
        meeting.setOrganisation(createOrganisation());
        meeting.getOrganisation().setOrganisationId("some_other_id");
        meeting.setMeetingUser(createMeetingUser(createOrganisation()));
        meeting.setEndTime(new Date());

        SchedulingInfoServiceImpl schedulingInfoService = createSchedulingInfoService();
        SchedulingInfo result = schedulingInfoService.attachMeetingToSchedulingInfo(meeting, null);

        Mockito.verify(poolFinderService, times(1)).findPoolSubject(Mockito.argThat(x -> x.getOrganisationId().equalsIgnoreCase(POOL_ORG)), Mockito.any());
        Mockito.verify(poolFinderService, times(1)).findPoolSubject(Mockito.argThat(x -> x.getOrganisationId().equalsIgnoreCase(OVERFLOW_POOL)), Mockito.any());

        assertNotNull(result);
        assertEquals("http://citizen_portal/?conference=uri-with-domain&pin=&start_dato=2019-10-07T12:00:00&join=1", result.getPortalLink());
        assertEquals(vmrStartTime, result.getvMRStartTime());
        assertTrue(result.getPoolOverflow());
        assertEquals(meeting.getOrganisation().getOrganisationId(), result.getOrganisation().getOrganisationId());
    }

    @Test
    public void testAttachMeetingToSchedulingInfoNoFreePool() throws NotValidDataException {
        UserContext userContext = new UserContextImpl(POOL_ORG, "test@test.dk", UserRole.ADMIN, null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);

        Calendar calendar = Calendar.getInstance();
        calendar.set(2019, Calendar.OCTOBER, 7, 12, 0, 0);
        Date startTime = calendar.getTime();
        calendar.add(Calendar.MINUTE, -10);

        Meeting meeting = new Meeting();
        meeting.setStartTime(startTime);
        meeting.setId(1L);
        meeting.setUuid(UUID.randomUUID().toString());
        meeting.setOrganisation(createOrganisation());

        SchedulingInfoServiceImpl schedulingInfoService = createSchedulingInfoService();
        SchedulingInfo result = schedulingInfoService.attachMeetingToSchedulingInfo(meeting, null);

        Mockito.verify(poolFinderService, times(1)).findPoolSubject(Mockito.argThat(x -> x.getOrganisationId().equalsIgnoreCase(POOL_ORG)), Mockito.any());
        Mockito.verify(poolFinderService, times(1)).findPoolSubject(Mockito.argThat(x -> x.getOrganisationId().equalsIgnoreCase(OVERFLOW_POOL)), Mockito.any());

        assertNull(result);
    }

    @Test
    public void testAttachMeetingToSchedulingInfoNoPoolOrganisation() throws NotValidDataException {
        UserContext userContext = new UserContextImpl(NON_POOL_ORG, "test@test.dk", UserRole.ADMIN, null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);

        Calendar calendar = Calendar.getInstance();
        calendar.set(2019, Calendar.OCTOBER, 7, 12, 0, 0);
        Date startTime = calendar.getTime();
        calendar.add(Calendar.MINUTE, -10);

        Meeting meeting = new Meeting();
        meeting.setStartTime(startTime);
        meeting.setId(1L);
        meeting.setUuid(UUID.randomUUID().toString());
        meeting.setOrganisation(createNonPoolOrganisation());
        meeting.getOrganisation().setPoolSize(null);

        OrganisationTree organisationTree = new OrganisationTree();
        organisationTree.setPoolSize(0);
        organisationTree.setCode(NON_POOL_ORG);
        organisationTree.setName("nonPoolOrg name");

        Mockito.when(organisationTreeServiceClient.getOrganisationTree(NON_POOL_ORG)).thenReturn(organisationTree);

        SchedulingInfoServiceImpl schedulingInfoService = createSchedulingInfoService();
        SchedulingInfo result = schedulingInfoService.attachMeetingToSchedulingInfo(meeting, null);

        Mockito.verify(poolFinderService, times(1)).findPoolSubject(Mockito.argThat(x -> x.getOrganisationId().equalsIgnoreCase(NON_POOL_ORG)), Mockito.any());

        Mockito.verify(organisationTreeServiceClient, times(1)).getOrganisationTree(NON_POOL_ORG);

        assertNull(result);
    }


    @Test
    public void testCanNotCreateSchedulingInfoOnNonPoolOrganisation() {
        CreateSchedulingInfoDto input = new CreateSchedulingInfoDto();
        input.setOrganizationId(NON_POOL_ORG);
        input.setSchedulingTemplateId(2L);

        SchedulingInfoServiceImpl schedulingInfoService = new SchedulingInfoServiceImpl(
                schedulingInfoRepository,
                null,
                null,
                null,
                meetingUserService,
                organizationRepository,
                organisationStrategy,
                userContextService,
                "overflow",
                organisationTreeServiceClient,
                auditService,
                new CustomUriValidatorImpl(),
                schedulingInfoEventPublisher,
                null,
                null,
                organisationServiceClientV2,
                videoPortalParser);

        assertThrows(NotValidDataException.class, () -> schedulingInfoService.createSchedulingInfo(input));
    }

    @Test
    public void testCanNotCreateSchedulingInfoOnNonExistingOrganisation() {
        CreateSchedulingInfoDto input = new CreateSchedulingInfoDto();
        input.setOrganizationId("non existing org");
        input.setSchedulingTemplateId(2L);

        SchedulingInfoServiceImpl schedulingInfoService = new SchedulingInfoServiceImpl(
                schedulingInfoRepository,
                null,
                null,
                null,
                meetingUserService,
                organizationRepository,
                organisationStrategy,
                userContextService,
                "overflow",
                organisationTreeServiceClient,
                auditService,
                new CustomUriValidatorImpl(),
                schedulingInfoEventPublisher,
                null,
                null,
                organisationServiceClientV2,
                videoPortalParser);

        assertThrows(NotValidDataException.class, () -> schedulingInfoService.createSchedulingInfo(input));
        Mockito.verifyNoMoreInteractions(auditService);
    }

    @Test
    public void testAttachMeetingToSchedulingInfoMicrophoneOff() throws PermissionDeniedException, NotValidDataException {
        Mockito.when(meetingUserService.getOrCreateCurrentMeetingUser()).thenReturn(createMeetingUser(createOrganisation()));

        var schedulingInfo = createSchedulingInfo();
        schedulingInfo.setId(123L);
        Mockito.when(poolFinderService.findPoolSubject(Mockito.argThat(x -> x.getOrganisationId().equalsIgnoreCase(POOL_ORG)), Mockito.any())).thenReturn(Optional.of(schedulingInfo));

        Calendar calendar = Calendar.getInstance();
        calendar.set(2019, Calendar.OCTOBER, 7, 12, 0, 0);
        Date startTime = calendar.getTime();
        calendar.add(Calendar.MINUTE, -10);
        Date vmrStartTime = calendar.getTime();

        Meeting meeting = new Meeting();
        meeting.setStartTime(startTime);
        meeting.setId(1L);
        meeting.setUuid(UUID.randomUUID().toString());
        meeting.setOrganisation(createOrganisation());
        meeting.setGuestMicrophone(GuestMicrophone.off);
        meeting.setMeetingUser(createMeetingUser(createOrganisation()));
        meeting.setEndTime(new Date());

        SchedulingInfoServiceImpl schedulingInfoService = createSchedulingInfoService();
        SchedulingInfo result = schedulingInfoService.attachMeetingToSchedulingInfo(meeting, null);

        assertNotNull(result);
        assertEquals("http://citizen_portal/?conference=uri-with-domain&pin=&start_dato=2019-10-07T12:00:00&muteMicrophone=off&join=1", result.getPortalLink());
        assertEquals(vmrStartTime, result.getvMRStartTime());
    }

    @Test
    public void testAttachMeetingToSchedulingInfoMicrophoneMuted() throws PermissionDeniedException, NotValidDataException {
        Mockito.when(meetingUserService.getOrCreateCurrentMeetingUser()).thenReturn(createMeetingUser(createOrganisation()));

        var schedulingInfo = createSchedulingInfo();
        schedulingInfo.setId(123L);
        Mockito.when(poolFinderService.findPoolSubject(Mockito.argThat(x -> x.getOrganisationId().equalsIgnoreCase(POOL_ORG)), Mockito.any())).thenReturn(Optional.of(schedulingInfo));

        Calendar calendar = Calendar.getInstance();
        calendar.set(2019, Calendar.OCTOBER, 7, 12, 0, 0);
        Date startTime = calendar.getTime();
        calendar.add(Calendar.MINUTE, -10);
        Date vmrStartTime = calendar.getTime();

        Meeting meeting = new Meeting();
        meeting.setStartTime(startTime);
        meeting.setId(1L);
        meeting.setUuid(UUID.randomUUID().toString());
        meeting.setOrganisation(createOrganisation());
        meeting.setGuestMicrophone(GuestMicrophone.muted);
        meeting.setMeetingUser(createMeetingUser(createOrganisation()));
        meeting.setEndTime(new Date());

        SchedulingInfoServiceImpl schedulingInfoService = createSchedulingInfoService();
        SchedulingInfo result = schedulingInfoService.attachMeetingToSchedulingInfo(meeting, null);

        assertNotNull(result);
        assertEquals("http://citizen_portal/?conference=uri-with-domain&pin=&start_dato=2019-10-07T12:00:00&muteMicrophone=muted&join=1", result.getPortalLink());
        assertEquals(vmrStartTime, result.getvMRStartTime());
    }

    @Test
    public void testReserveSchedulingInfo() throws RessourceNotFoundException {
        UserContext userContext = new UserContextImpl("poolOrg", "test@test.dk", UserRole.ADMIN, null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);

        var schedulingInfo = new SchedulingInfo();
        schedulingInfo.setId(123L);
        Mockito.when(poolFinderService.findPoolSubject(Mockito.argThat(x -> x.getOrganisationId().equalsIgnoreCase(POOL_ORG)), Mockito.any())).thenReturn(Optional.of(schedulingInfo));

        var schedulingInfoService = createSchedulingInfoService();

        var result = schedulingInfoService.reserveSchedulingInfo(
                VmrType.lecture,
                ViewType.one_main_zero_pips,
                ViewType.four_mains_zero_pips,
                VmrQuality.fullhd,
                true,
                true,
                true,
                false,
                false,
                randomString());
        assertNotNull(result);

        Mockito.verify(organizationRepository, times(1)).findByOrganisationId("poolOrg");
        Mockito.verify(poolFinderService, times(1)).findPoolSubject(Mockito.argThat(x -> x.getOrganisationId().equalsIgnoreCase(POOL_ORG)), Mockito.any());
        var schedulingInfoCaptor = ArgumentCaptor.forClass(SchedulingInfo.class);
        Mockito.verify(schedulingInfoRepository, times(1)).save(schedulingInfoCaptor.capture());
        assertNotNull(schedulingInfoCaptor.getValue());
        schedulingInfo = schedulingInfoCaptor.getValue();
        assertNotNull(schedulingInfo.getReservationId());
    }

    @Test
    public void testReserveSchedulingInfoNoFree() {
        UserContext userContext = new UserContextImpl("poolOrg", "test@test.dk", UserRole.ADMIN, null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);

        Mockito.reset(schedulingInfoRepository);
        var schedulingInfoService = createSchedulingInfoService();

        assertThrows(RessourceNotFoundException.class, () -> schedulingInfoService.reserveSchedulingInfo(VmrType.lecture,
                ViewType.one_main_zero_pips,
                ViewType.four_mains_zero_pips,
                VmrQuality.fullhd,
                true,
                true,
                true,
                false,
                false,
                randomString()));
    }

    @Test
    public void testGetSchedulingInfoByReservation() throws RessourceNotFoundException {
        UserContext userContext = new UserContextImpl("poolOrg", "test@test.dk", UserRole.ADMIN, null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);

        var schedulingInfoService = createSchedulingInfoService();

        var result = schedulingInfoService.getSchedulingInfoByReservation(reservationId);
        assertNotNull(result);

        Mockito.verify(schedulingInfoRepository, times(1)).findOneByReservationId(reservationId.toString());
    }

    @Test
    public void testGetSchedulingInfoByReservationNotFound() {
        UserContext userContext = new UserContextImpl("poolOrg", "test@test.dk", UserRole.ADMIN, null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);

        var schedulingInfoService = createSchedulingInfoService();

        assertThrows(RessourceNotFoundException.class, () -> schedulingInfoService.getSchedulingInfoByReservation(UUID.randomUUID()));
    }

    @Test
    public void testGetSchedulingInfoAwaitProvisionFilter() {
        var schedulingInfo1 = createSchedulingInfo(true);
        schedulingInfo1.setId(1L);
        var schedulingInfo2 = createSchedulingInfo(false);
        schedulingInfo2.setId(2L);
        var schedulingInfo3 = createSchedulingInfo(false);
        schedulingInfo3.setId(3L);
        schedulingInfo3.setPolicyManaged(true);
        Mockito.when(schedulingInfoRepository.findAllWithinStartAndEndTimeLessThenAndStatus(Mockito.any(), Mockito.eq(ProvisionStatus.AWAITS_PROVISION))).thenReturn(Arrays.asList(schedulingInfo1, schedulingInfo2, schedulingInfo3));

        var schedulingInfoService = createSchedulingInfoService(new CustomUriValidatorImpl());

        var result = schedulingInfoService.getSchedulingInfoAwaitsProvision();
        assertEquals(1, result.size());
        assertEquals(schedulingInfo2, result.getFirst());
    }

    @Test
    public void testGetSchedulingInfoAwaitsDeProvisionFilter() {
        var schedulingInfo1 = createSchedulingInfo(true);
        var schedulingInfo2 = createSchedulingInfo(false);
        var schedulingInfo3 = createSchedulingInfo(false);
        schedulingInfo3.setPolicyManaged(true);
        Mockito.when(schedulingInfoRepository.findAllWithinEndTimeLessThenAndStatus(Mockito.any(), Mockito.eq(ProvisionStatus.PROVISIONED_OK))).thenReturn(Arrays.asList(schedulingInfo1, schedulingInfo2, schedulingInfo3));

        var schedulingInfoService = createSchedulingInfoService(new CustomUriValidatorImpl());

        var result = schedulingInfoService.getSchedulingInfoAwaitsDeProvision();
        assertEquals(1, result.size());
        assertEquals(schedulingInfo2, result.getFirst());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"PROVISIONER", "PROVISIONER_USER"})
    void testGetSchedulingInfoByUuid_WhenUserIsProvisionerOrProvisionerUser_ReturnForAnyUuid(UserRole userRole) throws RessourceNotFoundException, PermissionDeniedException {
        var schedulingInfoService = createSchedulingInfoService();
        var input = UUID.randomUUID().toString();

        var userContext = new UserContextImpl("test-org", "test@test.dk", List.of(userRole, UserRole.USER), null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);

        var schedulingInfo = createSchedulingInfo();
        Mockito.when(schedulingInfoRepository.findOneByUuid(input)).thenReturn(schedulingInfo);

        var result = schedulingInfoService.getSchedulingInfoByUuid(input);
        assertEquals(schedulingInfo, result);

        Mockito.verifyNoInteractions(organisationServiceClientV2);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"ADMIN", "MEETING_PLANNER"})
    void testGetSchedulingInfoByUuid_WhenUserIsAdminOrPlanner_ReturnWhenSameOrgAsUser(UserRole userRole) throws RessourceNotFoundException, PermissionDeniedException {
        var schedulingInfoService = createSchedulingInfoService();
        var input = UUID.randomUUID().toString();
        var userOrganisation = "test-org";
        var schedInfoOrg = createOrganisation();
        schedInfoOrg.setOrganisationId(userOrganisation);

        var userContext = new UserContextImpl(userOrganisation, "test@test.dk", List.of(userRole, UserRole.USER), null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);

        var schedulingInfo = createSchedulingInfo();
        schedulingInfo.setOrganisation(schedInfoOrg);
        Mockito.when(schedulingInfoRepository.findOneByUuid(input)).thenReturn(schedulingInfo);

        var result = schedulingInfoService.getSchedulingInfoByUuid(input);
        assertEquals(schedulingInfo, result);

        Mockito.verifyNoInteractions(organisationServiceClientV2);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"ADMIN", "MEETING_PLANNER"})
    void testGetSchedulingInfoByUuid_WhenUserIsAdminOrPlanner_ReturnWhenSubOrgOfUser(UserRole userRole) throws RessourceNotFoundException, PermissionDeniedException {
        var schedulingInfoService = createSchedulingInfoService();
        var input = UUID.randomUUID().toString();
        var userOrganisation = "test-org";
        var schedInfoOrg = createOrganisation();
        schedInfoOrg.setOrganisationId("sched-info-org");

        var userContext = new UserContextImpl(userOrganisation, "test@test.dk", List.of(userRole, UserRole.USER), null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);


        var organisationDescendants = List.of(createRandomOrganisationSimple(), new OrganisationSimple(schedInfoOrg.getOrganisationId()), createRandomOrganisationSimple());
        Mockito.when(organisationServiceClientV2.getDescendantsOfOrganisation(userContext.getUserOrganisation()))
                .thenReturn(organisationDescendants);

        var schedulingInfo = createSchedulingInfo();
        schedulingInfo.setOrganisation(schedInfoOrg);
        Mockito.when(schedulingInfoRepository.findOneByUuid(input)).thenReturn(schedulingInfo);

        var result = schedulingInfoService.getSchedulingInfoByUuid(input);
        assertEquals(schedulingInfo, result);

        Mockito.verify(organisationServiceClientV2).getDescendantsOfOrganisation(userOrganisation);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"ADMIN", "MEETING_PLANNER"})
    void testGetSchedulingInfoByUuid_WhenUserIsAdminOrPlanner_PermissionDeniedNotInTree(UserRole userRole) {
        var schedulingInfoService = createSchedulingInfoService();
        var input = UUID.randomUUID().toString();
        var userOrganisation = "test-org";
        var schedInfoOrg = createOrganisation();
        schedInfoOrg.setOrganisationId("sched-info-org");

        var userContext = new UserContextImpl(userOrganisation, "test@test.dk", List.of(userRole, UserRole.USER), null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);

        var organisationDescendants = List.of(createRandomOrganisationSimple(), createRandomOrganisationSimple(), createRandomOrganisationSimple());
        Mockito.when(organisationServiceClientV2.getDescendantsOfOrganisation(userContext.getUserOrganisation()))
                .thenReturn(organisationDescendants);

        var schedulingInfo = createSchedulingInfo();
        schedulingInfo.setOrganisation(schedInfoOrg);
        Mockito.when(schedulingInfoRepository.findOneByUuid(input)).thenReturn(schedulingInfo);

        assertThrows(PermissionDeniedException.class, () -> schedulingInfoService.getSchedulingInfoByUuid(input));
        Mockito.verify(organisationServiceClientV2).getDescendantsOfOrganisation(userOrganisation);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"USER", "UNDEFINED"})
    void testGetSchedulingInfoByUuid_WhenUserIsNeitherProvisionerAdminOrPlanner_ReturnWhenSameOrgAsUser(UserRole userRole) throws RessourceNotFoundException, PermissionDeniedException {
        var schedulingInfoService = createSchedulingInfoService();
        var input = UUID.randomUUID().toString();
        var userOrganisation = "test-org";
        var schedInfoOrg = createOrganisation();
        schedInfoOrg.setOrganisationId(userOrganisation);

        var userContext = new UserContextImpl(userOrganisation, "test@test.dk", List.of(userRole, UserRole.USER), null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);

        var schedulingInfo = createSchedulingInfo();
        schedulingInfo.setOrganisation(schedInfoOrg);
        Mockito.when(schedulingInfoRepository.findOneByUuid(input)).thenReturn(schedulingInfo);

        var result = schedulingInfoService.getSchedulingInfoByUuid(input);
        assertEquals(schedulingInfo, result);

        Mockito.verifyNoInteractions(organisationServiceClientV2);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"USER", "UNDEFINED"})
    void testGetSchedulingInfoByUuid_WhenUserIsNeitherProvisionerAdminOrPlanner_PermissionDeniedNotSameOrg(UserRole userRole) {
        var schedulingInfoService = createSchedulingInfoService();
        var input = UUID.randomUUID().toString();
        var userOrganisation = "test-org";
        var schedInfoOrg = createOrganisation();
        schedInfoOrg.setOrganisationId("sched-info-org");

        var userContext = new UserContextImpl(userOrganisation, "test@test.dk", List.of(userRole, UserRole.USER), null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);

        var schedulingInfo = createSchedulingInfo();
        schedulingInfo.setOrganisation(schedInfoOrg);
        Mockito.when(schedulingInfoRepository.findOneByUuid(input)).thenReturn(schedulingInfo);

        assertThrows(PermissionDeniedException.class, () -> schedulingInfoService.getSchedulingInfoByUuid(input));
        Mockito.verifyNoInteractions(organisationServiceClientV2);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"PROVISIONER", "PROVISIONER_USER"})
    void getSchedulingInfo_WhenUserIsProvisionerOrProvisionerUser_ReturnsSchedulingInfoForAllOrganisations(UserRole userRole) {
        var schedulingInfoService = createSchedulingInfoService();
        var from = Mockito.mock(Date.class);
        var to = Mockito.mock(Date.class);
        var status = ProvisionStatus.PROVISIONED_OK;
        var userContext = new UserContextImpl("test-org", "test@test.dk", List.of(userRole, UserRole.USER), null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);
        var expectedSchedulingInfo = List.of(Mockito.mock(SchedulingInfo.class));
        Mockito.when(schedulingInfoRepository.findAllWithinAdjustedTimeIntervalAndStatus(from, to, status))
                .thenReturn(expectedSchedulingInfo);

        var schedulingInfo = schedulingInfoService.getSchedulingInfo(from, to, status);

        assertEquals(expectedSchedulingInfo, schedulingInfo);
        Mockito.verifyNoInteractions(organisationServiceClientV2);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"ADMIN", "MEETING_PLANNER"})
    void getSchedulingInfo_WhenUserIsAdminOrPlanner_ReturnsSchedulingInfoForAllOrganisations(UserRole userRole) {
        var schedulingInfoService = createSchedulingInfoService();
        var from = Mockito.mock(Date.class);
        var to = Mockito.mock(Date.class);
        var status = ProvisionStatus.PROVISIONED_OK;
        var userContext = new UserContextImpl("A", "test@test.dk", List.of(userRole, UserRole.USER), null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);
        var organisationDescendants = List.of(new OrganisationSimple("A"), new OrganisationSimple("B"), new OrganisationSimple("C"), new OrganisationSimple("D"));
        Mockito.when(organisationServiceClientV2.getDescendantsOfOrganisation(userContext.getUserOrganisation()))
                .thenReturn(organisationDescendants);
        var expectedSchedulingInfo = List.of(Mockito.mock(SchedulingInfo.class));
        Mockito.when(schedulingInfoRepository.findAllWithinAdjustedTimeIntervalAndStatusAndOrganisations(from, to, status, Set.of("A", "B", "C", "D")))
                .thenReturn(expectedSchedulingInfo);

        var schedulingInfo = schedulingInfoService.getSchedulingInfo(from, to, status);

        assertEquals(expectedSchedulingInfo, schedulingInfo);
        Mockito.verify(organisationServiceClientV2).getDescendantsOfOrganisation(userContext.getUserOrganisation());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"USER", "UNDEFINED"})
    void getSchedulingInfo_WhenUserIsNeitherProvisionerAdminOrPlanner_ReturnsSchedulingInfoForUserOrganisation(UserRole userRole) {
        var schedulingInfoService = createSchedulingInfoService();
        var from = Mockito.mock(Date.class);
        var to = Mockito.mock(Date.class);
        var status = ProvisionStatus.PROVISIONED_OK;
        var userContext = new UserContextImpl("A", "test@test.dk", List.of(userRole), null);
        Mockito.when(userContextService.getUserContext()).thenReturn(userContext);
        var expectedSchedulingInfo = List.of(Mockito.mock(SchedulingInfo.class));
        Mockito.when(schedulingInfoRepository.findAllWithinAdjustedTimeIntervalAndStatusAndOrganisations(from, to, status, Set.of("A")))
                .thenReturn(expectedSchedulingInfo);

        var schedulingInfo = schedulingInfoService.getSchedulingInfo(from, to, status);

        assertEquals(expectedSchedulingInfo, schedulingInfo);

        Mockito.verifyNoInteractions(organisationServiceClientV2);
    }

    private SchedulingInfo createSchedulingInfo(boolean newProvisioner) {
        var schedulingInfo = new SchedulingInfo();
        schedulingInfo.setNewProvisioner(newProvisioner);

        return schedulingInfo;
    }

    private SchedulingTemplate createSchedulingTemplate(long id) {
        SchedulingTemplate schedulingTemplate = new SchedulingTemplate();
        schedulingTemplate.setId(id);
        schedulingTemplate.setUriNumberRangeLow(1000L);
        schedulingTemplate.setUriNumberRangeHigh(2000L);
        schedulingTemplate.setUriPrefix("uri_prefix");
        schedulingTemplate.setUriDomain("test_domain");
        schedulingTemplate.setVMRAvailableBefore(10);
        schedulingTemplate.setMaxParticipants(10);
        schedulingTemplate.setIvrTheme("some theme");
        schedulingTemplate.setHostPinRequired(true);
        schedulingTemplate.setHostPinRangeLow(1000L);
        schedulingTemplate.setHostPinRangeHigh(2000L);
        schedulingTemplate.setGuestPinRequired(true);
        schedulingTemplate.setGuestPinRangeLow(4000L);
        schedulingTemplate.setGuestPinRangeHigh(5000L);
        schedulingTemplate.setEndMeetingOnEndTime(true);
        schedulingTemplate.setConferencingSysId(1111L);
        schedulingTemplate.setIsDefaultTemplate(false);
        schedulingTemplate.setVmrType(VmrType.conference);
        schedulingTemplate.setHostView(ViewType.one_main_seven_pips);
        schedulingTemplate.setGuestView(ViewType.two_mains_twentyone_pips);
        schedulingTemplate.setVmrQuality(VmrQuality.fullhd);
        schedulingTemplate.setEnableOverlayText(true);
        schedulingTemplate.setGuestsCanPresent(true);
        schedulingTemplate.setForcePresenterIntoMain(true);
        schedulingTemplate.setForceEncryption(false);
        schedulingTemplate.setMuteAllGuests(false);
        schedulingTemplate.setCustomPortalHost("some_portal_host");
        schedulingTemplate.setCustomPortalHost("some_portal_host");
        schedulingTemplate.setReturnUrl("some_return_url");
        schedulingTemplate.setVmrType(VmrType.conference);
        schedulingTemplate.setDirectMedia(DirectMedia.best_effort);
        schedulingTemplate.setCallType("template_call-type");

        return schedulingTemplate;
    }

    private SchedulingTemplate createSchedulingTemplateOtherOrg() {

        SchedulingTemplate schedulingTemplate = createSchedulingTemplate(SCHEDULING_TEMPLATE_ID_OTHER_ORG);
        schedulingTemplate.setOrganisation(createOrganisation(false, "some org id", 10L));

        return schedulingTemplate;
    }

    private SchedulingInfo createSchedulingInfo() {
        SchedulingInfo schedulingInfo = new SchedulingInfo();
        schedulingInfo.setVMRAvailableBefore(10);
        schedulingInfo.setUuid(schedulingInfoUuid.toString());
        schedulingInfo.setOrganisation(createOrganisation());
        schedulingInfo.setUriWithoutDomain("random_uri");
        schedulingInfo.setUriDomain("some_domain");
        schedulingInfo.setMeeting(new Meeting());
        schedulingInfo.getMeeting().setEndTime(new Date());
        schedulingInfo.setVmrType(VmrType.conference);
        schedulingInfo.setVmrQuality(VmrQuality.hd);
        schedulingInfo.setHostView(ViewType.one_main_zero_pips);
        schedulingInfo.setGuestView(ViewType.one_main_seven_pips);
        var meetingUser = new MeetingUser();
        meetingUser.setEmail("some_email");
        schedulingInfo.setMeetingUser(meetingUser);
        schedulingInfo.setCreatedTime(new Date());
        schedulingInfo.setSchedulingTemplate(schedulingTemplateIdOne);
        schedulingInfo.setvMRStartTime(new Date());
        schedulingInfo.setDirectMedia(DirectMedia.best_effort);
        schedulingInfo.setNewProvisioner(true);
        schedulingInfo.setUriWithDomain("uri-with-domain");
        schedulingInfo.setCallType("some_call-type");

        return schedulingInfo;
    }

    private SchedulingInfoServiceImpl createSchedulingInfoService() {
        return createSchedulingInfoService(new CustomUriValidatorImpl());
    }

    private SchedulingInfoServiceImpl createSchedulingInfoService(CustomUriValidator customUriValidator) {
        return createSchedulingInfoService(customUriValidator, new NewProvisionerOrganisationFilterImpl(Collections.emptyList()));
    }

    private SchedulingInfoServiceImpl createSchedulingInfoService(CustomUriValidator customUriValidator, NewProvisionerOrganisationFilter excludeOrganisationsFilter) {
        return new SchedulingInfoServiceImpl(
                schedulingInfoRepository,
                schedulingTemplateRepository,
                schedulingTemplateService,
                null,
                meetingUserService,
                organizationRepository,
                organisationStrategy,
                userContextService,
                OVERFLOW_POOL,
                organisationTreeServiceClient,
                auditService,
                customUriValidator,
                schedulingInfoEventPublisher,
                excludeOrganisationsFilter,
                poolFinderService,
                organisationServiceClientV2,
                videoPortalParser);
    }


    private Organisation createNonPoolOrganisation()  {
        return createOrganisation(false, NON_POOL_ORG, 2);
    }

    private Organisation createOrganisation(boolean poolEnabled, String orgId, long id)  {
        return TestDataHelper.createOrganisation(poolEnabled, orgId, id);
    }

    private dk.medcom.video.api.organisation.model.Organisation createNonPoolStrategyOrganisation() {
        dk.medcom.video.api.organisation.model.Organisation organisation = new dk.medcom.video.api.organisation.model.Organisation();
        organisation.setPoolSize(null);
        organisation.setCode(NON_POOL_ORG);

        return organisation;
    }

    private dk.medcom.video.api.organisation.model.Organisation createStrategyOrganisation() {
        dk.medcom.video.api.organisation.model.Organisation organisation = new dk.medcom.video.api.organisation.model.Organisation();
        organisation.setPoolSize(10);
        organisation.setCode(POOL_ORG);

        return organisation;
    }

    private dk.medcom.video.api.organisation.model.Organisation createPolicyManagedStrategyOrganisation() {
        dk.medcom.video.api.organisation.model.Organisation organisation = new dk.medcom.video.api.organisation.model.Organisation();
        organisation.setCode(POLICY_MANAGED_ORG);
        organisation.setPolicyServerEnabled(true);

        return organisation;
    }

    private Organisation createOrganisation() {
        return createOrganisation(true, POOL_ORG, 1);
    }

    private Organisation createOverflowPool() {
        return createOrganisation(true, OVERFLOW_POOL, 3);
    }

    private OrganisationSimple createRandomOrganisationSimple() {
        return new OrganisationSimple(UUID.randomUUID().toString());
    }

    private String randomString() {
        return UUID.randomUUID().toString();
    }
}
