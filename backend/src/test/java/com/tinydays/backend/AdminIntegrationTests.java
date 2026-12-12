package com.tinydays.backend;

import com.tinydays.backend.dto.animal.ShelterIntakeDtos;

import com.tinydays.backend.entity.admin.AdminAccount;
import com.tinydays.backend.entity.animal.Animal;
import com.tinydays.backend.entity.animal.AnimalAction;
import com.tinydays.backend.entity.animal.AnimalAsset;
import com.tinydays.backend.entity.animal.FarmAnimal;
import com.tinydays.backend.entity.farm.Farm;
import com.tinydays.backend.entity.farm.FarmGrade;
import com.tinydays.backend.entity.farm.FarmInventoryItem;
import com.tinydays.backend.entity.member.Member;
import com.tinydays.backend.entity.world.WorldAsset;
import com.tinydays.backend.mapper.admin.AdminAccountRepository;
import com.tinydays.backend.mapper.animal.AnimalAssetRepository;
import com.tinydays.backend.mapper.animal.AnimalRepository;
import com.tinydays.backend.mapper.animal.FarmAnimalRepository;
import com.tinydays.backend.mapper.auth.ClientSessionRepository;
import com.tinydays.backend.mapper.auth.MemberSocialRepository;
import com.tinydays.backend.mapper.farm.DecorationPlacementRepository;
import com.tinydays.backend.mapper.farm.FarmInventoryRepository;
import com.tinydays.backend.mapper.farm.FarmRepository;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.mapper.world.WorldAssetRepository;
import com.tinydays.backend.service.admin.AdminAccountService;
import com.tinydays.backend.service.animal.AnimalCareService;
import com.tinydays.backend.service.animal.AnimalService;
import com.tinydays.backend.service.animal.AnimalShelterService;
import com.tinydays.backend.service.animal.DailyShelterVisitorService;
import com.tinydays.backend.service.animal.ShelterIntakeService;
import com.tinydays.backend.service.auth.ClientAccountService;
import com.tinydays.backend.service.auth.DesktopLoginService;
import com.tinydays.backend.service.farm.DecorationService;
import com.tinydays.backend.service.world.WorldAssetService;
import com.tinydays.backend.storage.AnimalAssetStorage;
import com.tinydays.backend.storage.StorageException;

import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.*;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.time.Instant;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminIntegrationTests {
    @Test
    void weatherIsPublicAndAccessibleFromDesktop() throws Exception {
        mvc.perform(get("/api/client/weather").header("Origin", "tiny-days://app"))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", "tiny-days://app"))
            .andExpect(jsonPath("$.mode").value("none"))
            .andExpect(jsonPath("$.nextRefreshAt").exists());
        mvc.perform(get("/api/client/me")).andExpect(status().isUnauthorized());
    }

    private static final String LOGIN = "test-admin";
    private static final String PASSWORD = "Local-test-password-123!";
    @Autowired WorldAssetRepository worldAssets;
    @Autowired WorldAssetService worldService;
    @Autowired MemberRepository members;
    @Autowired ClientAccountService clientAccounts;
    @Autowired DesktopLoginService desktopLogins;
    @Autowired ClientSessionRepository clientSessions;
    @Autowired MemberSocialRepository socials;
    @Autowired FarmRepository farms;
    @Autowired com.tinydays.backend.service.friend.FriendService friendService;
    @Autowired com.tinydays.backend.mapper.friend.FriendMapper friendMapper;
    @Autowired com.tinydays.backend.service.auth.AccountWithdrawalService withdrawalService;
    @Autowired com.tinydays.backend.service.farm.FarmGiftService gifts;
    @Autowired com.tinydays.backend.service.farm.AnimalBasketService baskets;
    @Autowired FarmInventoryRepository tileInventory;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired DecorationService decorations;
    @Autowired DecorationPlacementRepository decorationPlacements;
    @Autowired MockMvc mvc;
    @Autowired AdminAccountRepository admins;
    @Autowired AnimalRepository animals;
    @Autowired AnimalAssetRepository assets;
    @Autowired AnimalService service;
    @Autowired AnimalShelterService shelter;
    @Autowired AnimalCareService care;
    @Autowired FarmAnimalRepository ownedAnimals;
    @Autowired AdminAccountService adminService;
    @Autowired PasswordEncoder encoder;
    @MockitoBean AnimalAssetStorage storage;

    @BeforeEach void prepare() {
        jdbc.update("delete from mb_friend_news");
        jdbc.update("delete from gm_friend_gift");
        jdbc.update("delete from mb_friend_daily");
        jdbc.update("delete from mb_friend_pair");
        jdbc.update("delete from mb_friend_code");
        jdbc.update("delete from gm_shelter_visitor_day");
        jdbc.update("delete from gm_board_post");
        jdbc.update("delete from gm_farm_animal where farm_id is null");
        jdbc.update("delete from gm_shelter_intake_day");
        farms.deleteAll(); jdbc.update("delete from gm_walk_place"); clientSessions.deleteAll(); socials.deleteAll();
        worldAssets.deleteAll(); members.deleteAll();
        assets.deleteAll(); jdbc.update("delete from gm_animal where parent_animal_id is not null"); animals.deleteAll(); admins.deleteAll();
        admins.saveAndFlush(new AdminAccount(LOGIN, encoder.encode(PASSWORD), "테스트 관리자"));
    }

    @Test void sharedInventoryListsQuantitiesByCategoryAndRejectsEquippingDecorations() throws Exception {
        UUID floor=defaultFloor();
        UUID decoration=worldService.create("structures",Map.of("code","small_grass","name","작은 풀","description","농장에 놓을 수 있는 작은 풀입니다.","active","true"));
        UUID member=clientAccounts.googleLogin(googleUser("shared-inventory","shared-inventory@example.com",true));
        clientAccounts.createFarm(member,Map.of("name","장식농장"));
        UUID farm=farms.findByMemberId(member).orElseThrow().getId();
        tileInventory.saveAndFlush(new FarmInventoryItem(farm,decoration,"STRUCTURE",5));
        var toy=worldAssets.saveAndFlush(new WorldAsset("TOY","toy01","장난감","",true));
        jdbc.update("INSERT INTO gm_toy_item(item_id) VALUES (?)",toy.getId());
        tileInventory.saveAndFlush(new FarmInventoryItem(farm,toy.getId(),"TOY",2));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM gm_decoration_object WHERE item_id=?",Integer.class,decoration)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM gm_floor_object WHERE item_id=?",Integer.class,floor)).isEqualTo(1);
        String token=clientAccounts.issueSession(member);
        mvc.perform(get("/api/client/farm/tiles").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3))
            .andExpect(jsonPath("$[?(@.category == 'DECORATION')].quantity").value(org.hamcrest.Matchers.contains("5")))
            .andExpect(jsonPath("$[?(@.category == 'DECORATION')].description").value(org.hamcrest.Matchers.contains("농장에 놓을 수 있는 작은 풀입니다.")))
            .andExpect(jsonPath("$[?(@.category == 'FLOOR')].quantity").value(org.hamcrest.Matchers.contains("1")))
            .andExpect(jsonPath("$[?(@.category == 'TOY')].quantity").value(org.hamcrest.Matchers.contains("2")));
        mvc.perform(post("/api/client/farm/tiles/"+decoration+"/equip").header("Authorization","Bearer "+token))
            .andExpect(status().isConflict());
        assertThat(farms.findByMemberId(member).orElseThrow().getEquippedMapAssetId()).isEqualTo(floor);
        assertThatThrownBy(()->worldService.delete("structures",decoration)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void decorationsPlaceMoveRecoverAndPersistWithoutConsumingOwnership() throws Exception {
        UUID member=clientAccounts.googleLogin(googleUser("decorate","decorate@example.com",true));
        clientAccounts.createFarm(member,Map.of("name","배치농장"));
        UUID item=ownedGrass(member,2);
        String token=clientAccounts.issueSession(member);
        UUID placement=UUID.randomUUID();
        String body="{\"id\":\""+placement+"\",\"itemId\":\""+item+"\",\"position\":0.25}";
        mvc.perform(get("/api/client/farm/decorations")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/client/farm/decorations").header("Authorization","Bearer "+token)
            .contentType("application/json").content(body)).andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].quantity").value("2")).andExpect(jsonPath("$.items[0].available").value("1"));
        // Retrying a successful request must not reserve another copy.
        mvc.perform(post("/api/client/farm/decorations").header("Authorization","Bearer "+token)
            .contentType("application/json").content(body)).andExpect(status().isOk())
            .andExpect(jsonPath("$.placements.length()").value(1));
        mvc.perform(post("/api/client/farm/decorations/"+placement+"/move").header("Authorization","Bearer "+token)
            .contentType("application/json").content("{\"position\":0.8,\"version\":0}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.placements[0].position").value(0.8));
        mvc.perform(get("/api/client/farm/decorations").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.placements[0].position").value(0.8));
        mvc.perform(post("/api/client/farm/decorations/"+placement+"/remove").header("Authorization","Bearer "+token)
            .contentType("application/json").content("{\"version\":0}")).andExpect(status().isConflict());
        mvc.perform(post("/api/client/farm/decorations/"+placement+"/remove").header("Authorization","Bearer "+token)
            .contentType("application/json").content("{\"version\":1}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].available").value("2"));
        assertThat(decorationPlacements.findById(placement)).isEmpty();
        assertThat(tileInventory.findByFarmIdAndWorldAssetId(farms.findByMemberId(member).orElseThrow().getId(),item).orElseThrow().getQuantity()).isEqualTo(2);
    }

    @Test void decorationsRejectOtherOwnersInvalidPositionsAndUnavailableItems() throws Exception {
        UUID member=clientAccounts.googleLogin(googleUser("decorate-owner","decorate-owner@example.com",true));
        UUID other=clientAccounts.googleLogin(googleUser("decorate-other","decorate-other@example.com",true));
        clientAccounts.createFarm(member,Map.of("name","주인농장"));
        clientAccounts.createFarm(other,Map.of("name","다른농장"));
        UUID item=ownedGrass(member,1), placed=UUID.randomUUID();
        decorations.place(member,placed,item,0.5);
        String owner=clientAccounts.issueSession(member), stranger=clientAccounts.issueSession(other);
        mvc.perform(get("/api/client/farm/decorations/items/"+item+"/image").header("Authorization","Bearer "+stranger))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/client/farm/inventory/"+item+"/image")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/client/farm/inventory/"+item+"/image").header("Authorization","Bearer "+stranger))
            .andExpect(status().isForbidden());
        when(storage.read(worldService.get("structures",item).getObjectKey())).thenReturn(png().getBytes());
        mvc.perform(get("/api/client/farm/decorations/items/"+item+"/image").header("Authorization","Bearer "+owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.frameWidth").value(16));
        mvc.perform(get("/api/client/farm/inventory/"+item+"/image").header("Authorization","Bearer "+owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.frameWidth").value(16));
        mvc.perform(post("/api/client/farm/decorations/"+placed+"/move").header("Authorization","Bearer "+stranger)
            .contentType("application/json").content("{\"position\":0.3,\"version\":0}"))
            .andExpect(status().isNotFound());
        mvc.perform(post("/api/client/farm/decorations/"+placed+"/remove").header("Authorization","Bearer "+stranger)
            .contentType("application/json").content("{\"version\":0}"))
            .andExpect(status().isNotFound());
        mvc.perform(post("/api/client/farm/decorations/"+placed+"/move").header("Authorization","Bearer "+owner)
            .contentType("application/json").content("{\"position\":1.1,\"version\":0}"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/client/farm/decorations").header("Authorization","Bearer "+owner)
            .contentType("application/json").content("{}"))
            .andExpect(status().isBadRequest());
        assertThatThrownBy(()->decorations.place(member,UUID.randomUUID(),item,Double.NaN)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(()->decorations.place(member,UUID.randomUUID(),item,0.2)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        var asset=worldService.get("structures",item);
        worldService.update("structures",item,Map.of("version",Long.toString(asset.getVersion()),"name","비활성 풀"));
        // Inactive decorations can still be recovered.
        decorations.remove(member,placed,0);
        assertThatThrownBy(()->decorations.place(member,UUID.randomUUID(),item,0.2)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }

    @Test void replacingDecorationImageChangesTheVersionReturnedToTheGame() throws Exception {
        UUID member=clientAccounts.googleLogin(googleUser("replace-grass","replace-grass@example.com",true));
        clientAccounts.createFarm(member,Map.of("name","교체농장"));
        UUID item=ownedGrass(member,1);
        decorations.place(member,UUID.randomUUID(),item,0.5);
        var before=worldService.get("structures",item);
        long previousVersion=before.getVersion();
        String previousKey=before.getObjectKey();
        worldService.upload("structures",item,Map.of("version",Long.toString(previousVersion),"frameWidth","32","frameHeight","16","frameCount","1","fps","1"),png());
        var after=worldService.get("structures",item);
        assertThat(after.getObjectKey()).isNotEqualTo(previousKey);
        assertThat(after.getVersion()).isGreaterThan(previousVersion);
        String token=clientAccounts.issueSession(member);
        mvc.perform(get("/api/client/farm/decorations").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].imageVersion").value(Long.toString(after.getVersion())));
        when(storage.read(after.getObjectKey())).thenReturn(png().getBytes());
        mvc.perform(get("/api/client/farm/decorations/items/"+item+"/image").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.frameWidth").value(32));
        verify(storage).read(after.getObjectKey());
    }

    @Test void simultaneousDecorationPlacementCannotExceedOwnedQuantity() throws Exception {
        UUID member=clientAccounts.googleLogin(googleUser("decorate-race","decorate-race@example.com",true));
        clientAccounts.createFarm(member,Map.of("name","동시배치"));
        UUID item=ownedGrass(member,5);
        var start=new java.util.concurrent.CountDownLatch(1);
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(8)) {
            var tasks=new ArrayList<java.util.concurrent.Future<Boolean>>();
            for(int index=0;index<8;index++) tasks.add(executor.submit(()->{
                start.await();
                try { decorations.place(member,UUID.randomUUID(),item,0.5); return true; }
                catch(org.springframework.web.server.ResponseStatusException exception) {
                    assertThat(exception.getStatusCode().value()).isEqualTo(409); return false;
                }
            }));
            start.countDown(); int success=0;
            for(var task:tasks) if(task.get(20,java.util.concurrent.TimeUnit.SECONDS)) success++;
            assertThat(success).isEqualTo(5);
        }
        assertThat(decorations.state(member).placements()).hasSize(5);
        assertThat(decorations.state(member).items().getFirst().available()).isEqualTo("0");
    }

    private UUID ownedGrass(UUID member, long quantity) throws Exception {
        UUID id=worldService.create("structures",Map.of("code","grass_"+UUID.randomUUID(),"name","작은 풀","active","true"));
        worldService.upload("structures",id,Map.of("version","0","frameWidth","16","frameHeight","16","frameCount","1","fps","1"),png());
        tileInventory.saveAndFlush(new FarmInventoryItem(farms.findByMemberId(member).orElseThrow().getId(),id,"STRUCTURE",quantity));
        return id;
    }

    @Test void websiteIsPublicWhileAdminAndClientDataRemainProtected() throws Exception {
        for (String page : List.of("privacy", "terms")) {
            mvc.perform(get("/" + page)).andExpect(status().isOk()).andExpect(view().name("website/policy"))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("공개 준비 중인 초안"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("[확정 필요"))))
                .andExpect(content().string(containsString("tiny.days.service@gmail.com")));
        }
        mvc.perform(get("/api/client/policies")).andExpect(status().isOk())
            .andExpect(jsonPath("$.registrationEnabled").value(true))
            .andExpect(jsonPath("$.draft").value(false));
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(view().name("website/index"))
            .andExpect(content().string(containsString("당신의 바탕화면에")))
            .andExpect(content().string(containsString("/website/website.css")))
            .andExpect(content().string(containsString("href=\"/website/downloads/Tiny-Days-Setup.exe\"")))
            .andExpect(content().string(containsString("download=\"Tiny-Days-Setup.exe\"")));
        mvc.perform(get("/website/website.css")).andExpect(status().isOk());
        for(String image:List.of("logo.png","morning.png","shelter.png","sprout.png"))
            mvc.perform(get("/website/images/"+image)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get("/admin")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/animals")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/api/client/me")).andExpect(status().isUnauthorized());
    }

    @Test void websiteRejectsPathTraversalForAnonymousAndAdminRequests() throws Exception {
        var paths=List.of(
            "/website/downloads/../../application-test.properties",
            "/website/downloads/../../../application-test.properties",
            "/website/downloads/../images/logo.png",
            "/website/downloads/%2e%2e/%2e%2e/application-test.properties",
            "/website/downloads/%2E%2E%2F%2E%2E%2Fapplication-test.properties",
            "/website/downloads/..%2f..%2fapplication-test.properties",
            "/website/downloads/%252e%252e%252fapplication-test.properties",
            "/website/downloads/..%5c..%5capplication-test.properties",
            "/website/downloads/..;/../application-test.properties",
            "/website/downloads/Tiny-Days-Setup.exe/..",
            "/website/downloads/%00/application-test.properties"
        );
        for(String path:paths) {
            // A URI preserves the attack's percent escapes instead of encoding them again.
            mvc.perform(get(java.net.URI.create(path))).andExpect(status().isBadRequest());
            mvc.perform(get(java.net.URI.create(path)).with(user(LOGIN).roles("ADMIN")))
                .andExpect(status().isBadRequest());
        }
        for(String path:List.of("/website/", "/website/images/", "/website/downloads/", "/website/downloads/missing.exe")) {
            mvc.perform(get(path)).andExpect(status().is3xxRedirection());
            mvc.perform(get(path).with(user(LOGIN).roles("ADMIN"))).andExpect(status().isForbidden());
        }
        // A browser may normalize ../ before sending it; the resulting URL is still protected.
        mvc.perform(get("/application-test.properties").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isForbidden());
    }

    @Test void loginAndEmptyDashboardRender() throws Exception {
        mvc.perform(get("/admin/login")).andExpect(status().isOk()).andExpect(content().string(containsString("관리자 로그인")));
        var login = mvc.perform(formLogin("/admin/login").user("loginId", LOGIN).password(PASSWORD))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/admin")).andReturn();
        var session = (org.springframework.mock.web.MockHttpSession) login.getRequest().getSession(false);
        mvc.perform(get("/admin").session(session)).andExpect(status().isOk())
            .andExpect(content().string(containsString("동물 에셋 관리")))
            .andExpect(content().string(containsString("<main><h1>대시보드</h1></main>")));
        mvc.perform(post("/admin/logout").session(session).with(csrf())).andExpect(redirectedUrl("/admin/login?logout"));
    }

    @Test void pagesAndFilesRequireAdminAndMutationsRequireCsrf() throws Exception {
        mvc.perform(get("/admin/animals")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/animals/assets/" + UUID.randomUUID() + "/image")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/animals").with(user("member").roles("USER"))).andExpect(status().isForbidden());
        mvc.perform(post("/admin/animals").with(user(LOGIN).roles("ADMIN")).param("code", "quokka").param("name", "쿼카")).andExpect(status().isForbidden());
        assertThat(animals.count()).isZero();
        mvc.perform(get("/api/unimplemented").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isForbidden());
    }

    @Test void removedAdminSessionIsRejected() throws Exception {
        admins.deleteAll();
        mvc.perform(get("/admin/animals").with(user(LOGIN).roles("ADMIN")))
            .andExpect(redirectedUrl("/admin/login?expired"));
    }

    @Test void createsSearchesAndUpdatesAnimalWithoutDto() throws Exception {
        mvc.perform(get("/admin/animals/new").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk());
        var result = mvc.perform(post("/admin/animals").with(user(LOGIN).roles("ADMIN")).with(csrf())
            .param("name", "쿼카").param("description", "작은 쿼카").param("active", "true"))
            .andExpect(status().is3xxRedirection()).andReturn();
        var animal = animals.findAll().getFirst();
        mvc.perform(get(result.getResponse().getRedirectedUrl()).with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("PNG + JSON 통합 시트 등록 / 교체")));
        mvc.perform(get("/admin/animals").param("keyword", "쿼카").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString(animal.getCode())));
        mvc.perform(post("/admin/animals/" + animal.getId()).with(user(LOGIN).roles("ADMIN")).with(csrf())
            .param("name", "쿼카 수정").param("description", "").param("version", Long.toString(animal.getVersion())))
            .andExpect(status().is3xxRedirection());
        assertThat(service.get(animal.getId()).getName()).isEqualTo("쿼카 수정");
        assertThat(service.get(animal.getId()).isActive()).isFalse();
        mvc.perform(post("/admin/animals").with(user(LOGIN).roles("ADMIN")).with(csrf()).param("code", "quokka").param("name", "중복"))
            .andExpect(status().is3xxRedirection());
        assertThat(animals.findAll()).extracting(Animal::getCode).doesNotHaveDuplicates();
        assertThat(service.get(animal.getId()).getCode()).isEqualTo(animal.getCode());
    }

    @Test void allFiveCatalogFormsGenerateCodesAndPreserveLegacyCodesOnUpdate() throws Exception {
        mvc.perform(get("/admin/animals/new").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(containsString("name=\"code\""))));
        mvc.perform(post("/admin/animals").with(user(LOGIN).roles("ADMIN")).with(csrf()).param("name","기본동물"))
            .andExpect(status().is3xxRedirection());
        var parent=animals.findAll().getFirst();
        mvc.perform(post("/admin/animals/"+parent.getId()+"/children").with(user(LOGIN).roles("ADMIN")).with(csrf())
            .param("name","성장동물").param("probability","100"))
            .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        mvc.perform(get("/admin/animals/"+parent.getId()).with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(containsString("name=\"code\""))));
        service.create(Map.of("name","같은이름","code",parent.getCode()));
        assertThat(animals.findAll()).hasSize(3).extracting(Animal::getCode).doesNotHaveDuplicates()
            .allSatisfy(code->assertThat(code).matches("animal_[a-f0-9]{32}"));
        jdbc.update("update gm_animal set code=? where animal_id=?","legacy_animal",parent.getId());
        service.update(parent.getId(),Map.of("name","수정동물","version",Long.toString(parent.getVersion()),"code","ignored"));
        assertThat(service.get(parent.getId()).getCode()).isEqualTo("legacy_animal");
        for(var section:List.of("structures","maps","toys")) {
            var base="/admin/"+section;
            mvc.perform(get(base+"/new").with(user(LOGIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(containsString("name=\"code\""))));
            mvc.perform(post(base).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("name","새아이템"))
                .andExpect(status().is3xxRedirection());
            var item=worldAssets.findAll().stream().filter(a->a.getType().equals(WorldAssetService.typeFor(section))).findFirst().orElseThrow();
            assertThat(item.getCode()).matches(WorldAssetService.typeFor(section).toLowerCase(Locale.ROOT)+"_[a-f0-9]{32}");
            var second=worldService.create(section,Map.of("name","새아이템","code",item.getCode()));
            assertThat(worldService.get(section,second).getCode()).isNotEqualTo(item.getCode());
            jdbc.update("update gm_item set code=? where item_id=?","legacy_"+section,item.getId());
            worldService.update(section,item.getId(),Map.of("name","수정아이템","version",Long.toString(item.getVersion()),"code","ignored"));
            assertThat(worldService.get(section,item.getId()).getCode()).isEqualTo("legacy_"+section);
            mvc.perform(get(base+"/"+item.getId()).with(user(LOGIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(containsString("name=\"code\""))));
        }
    }
    @Test void uploadsPreviewsReplacesAndDeletesSprites() throws Exception {
        UUID animalId = createAnimal("quokka");
        upload(animalId, png(), "4").andExpect(status().is3xxRedirection());
        var first = assets.findAll().getFirst();
        assertThat(first.getFrameCount()).isEqualTo(4);
        assertThat(first.getImageWidth()).isEqualTo(64);
        when(storage.read(first.getObjectKey())).thenReturn(png().getBytes());
        mvc.perform(get("/admin/animals/assets/" + first.getId() + "/image").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get("/admin/animals/" + animalId).with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("sprite-preview")));
        upload(animalId, png(), "4").andExpect(status().is3xxRedirection());
        var replacement = assets.findAll().getFirst();
        assertThat(assets.count()).isEqualTo(1);
        assertThat(replacement.getObjectKey()).isNotEqualTo(first.getObjectKey());
        verify(storage).delete(first.getObjectKey());
        mvc.perform(post("/admin/animals/" + animalId + "/assets/" + replacement.getId() + "/delete")
            .with(user(LOGIN).roles("ADMIN")).with(csrf())).andExpect(status().is3xxRedirection());
        assertThat(assets.count()).isZero();
        verify(storage).delete(replacement.getObjectKey());
    }

    @Test void rejectsInvalidFileAndGridBeforeUploading() throws Exception {
        UUID id = createAnimal("quokka");
        upload(id, new MockMultipartFile("file", "fake.png", "image/png", "not a PNG".getBytes()), "1")
            .andExpect(flash().attribute("assetError", containsString("PNG")));
        upload(id, png(), "5").andExpect(flash().attribute("assetError", containsString("프레임")));
        assertThat(assets.count()).isZero();
        verifyNoInteractions(storage);
    }

    private List<MultipartFile> animalPair(String name) throws Exception {
        var output=new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(384,240,BufferedImage.TYPE_INT_ARGB),"png",output);
        String json;
        try(var input=getClass().getResourceAsStream("/static/admin/templates/animal-spritesheet.json")) {
            json=new String(input.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).replace("rabbit.png",name+".png");
        }
        return List.of(new MockMultipartFile("files",name+".png","image/png",output.toByteArray()),
            new MockMultipartFile("files",name+".json","application/json",json.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
    @Test void bulkAnimalsRegisterPairedSheetsAndMetadataWithoutOpeningEachDetail() throws Exception {
        var first=animalPair("쿼카"); var second=animalPair("토끼");
        mvc.perform(get("/admin/animals/bulk")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/animals/bulk").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("data-bulk-animals")));
        mvc.perform(multipart("/admin/animals/bulk").file((MockMultipartFile)first.get(0)).file((MockMultipartFile)first.get(1))
            .param("carePoints","17").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isForbidden());
        mvc.perform(multipart("/admin/animals/bulk").file((MockMultipartFile)second.get(1)).file((MockMultipartFile)first.get(0))
            .file((MockMultipartFile)second.get(0)).file((MockMultipartFile)first.get(1))
            .param("carePoints","17").param("active","true").with(user(LOGIN).roles("ADMIN")).with(csrf()))
            .andExpect(redirectedUrl("/admin/animals")).andExpect(flash().attribute("message","2종 동물을 등록했어요."));
        assertThat(animals.findAll()).hasSize(2).extracting(Animal::getName).containsExactlyInAnyOrder("쿼카","토끼");
        assertThat(animals.findAll()).extracting(Animal::getCode).doesNotHaveDuplicates();
        for(var animal:animals.findAll()) {
            assertThat(animal.getParentAnimalId()).isNull(); assertThat(animal.getCarePoints()).isEqualTo(17);
            assertThat(animal.isActive()).isTrue(); assertThat(animal.getCode()).startsWith("animal_");
            var sheet=service.listAssets(animal.getId()).getFirst();
            assertThat(sheet.getAction()).isEqualTo(AnimalAction.SHEET); assertThat(sheet.getFrameWidth()).isEqualTo(48);
            assertThat(sheet.getAnimationJson()).contains(animal.getName()+".png");
        }
        mvc.perform(get("/admin/animals").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk());
    }
    @Test void bulkGrowthAnimalsUsePerNameProbabilitiesAndTheSelectedRoot() throws Exception {
        var root=service.create(Map.of("name","기본토끼","carePoints","25","active","true"));
        var first=animalPair("분홍토끼"); var second=animalPair("검정토끼");
        mvc.perform(get("/admin/animals/"+root+"/children/bulk").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("data-children=\"true\"")));
        mvc.perform(multipart("/admin/animals/"+root+"/children/bulk").file((MockMultipartFile)second.get(1))
            .file((MockMultipartFile)first.get(0)).file((MockMultipartFile)second.get(0)).file((MockMultipartFile)first.get(1))
            .param("probability_분홍토끼","33.33").param("probability_검정토끼","66.67").param("active","true")
            .with(user(LOGIN).roles("ADMIN")).with(csrf()))
            .andExpect(redirectedUrl("/admin/animals/"+root+"#children"));
        assertThat(service.children(root)).hasSize(2);
        for(var child:service.children(root)) {
            assertThat(child.getEvolutionWeight()).isEqualTo(child.getName().equals("분홍토끼") ? 3333 : 6667);
            assertThat(service.listAssets(child.getId())).hasSize(1);
        }
        assertThat(service.growthReady(root)).isTrue(); assertThat(service.get(root).getCarePoints()).isEqualTo(25);
        var child=service.children(root).getFirst().getId();
        mvc.perform(get("/admin/animals/"+child+"/children/bulk").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isNotFound());
        assertThatThrownBy(()->service.createBulk(child,Map.of(),first)).hasMessageContaining("기본 동물");
    }
    @Test void bulkAnimalPairingAndMetadataErrorsDoNotCreatePartialCatalogs() throws Exception {
        var pair=animalPair("토끼"); var other=animalPair("쿼카");
        assertThatThrownBy(()->service.createBulk(null,Map.of(),List.of())).hasMessageContaining("50쌍");
        assertThatThrownBy(()->service.createBulk(null,Map.of(),List.of(pair.get(0)))).hasMessageContaining("함께 선택");
        assertThatThrownBy(()->service.createBulk(null,Map.of(),List.of(pair.get(0),pair.get(1),pair.get(0)))).hasMessageContaining("두 번");
        assertThatThrownBy(()->service.createBulk(null,Map.of(),List.of(pair.get(0),pair.get(1),other.get(0),
            new MockMultipartFile("files","쿼카.json","application/json","{}".getBytes())))).hasMessageContaining("JSON");
        assertThatThrownBy(()->service.createBulk(null,Map.of(),List.of(other.get(0),
            new MockMultipartFile("files","쿼카.json","application/json",pair.get(1).getBytes())))).hasMessageContaining("image");
        assertThat(animals.findAll()).isEmpty(); assertThat(assets.findAll()).isEmpty(); verifyNoInteractions(storage);
        var root=service.create(Map.of("name","기본"));
        for(var chance:List.of("","-1","101","0.001"))
            assertThatThrownBy(()->service.createBulk(root,Map.of("probability_토끼",chance),pair)).hasMessageContaining("성장 확률");
        assertThat(service.children(root)).isEmpty(); verifyNoInteractions(storage);
    }
    @Test void bulkAnimalStorageFailureRollsBackCatalogsAndCleansUploadedSheets() throws Exception {
        var files=new ArrayList<MultipartFile>(animalPair("토끼")); files.addAll(animalPair("쿼카"));
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        doAnswer(invocation->{if(calls.incrementAndGet()==2) throw new StorageException(); return null;})
            .when(storage).upload(anyString(),any(byte[].class));
        assertThatThrownBy(()->service.createBulk(null,Map.of(),files)).isInstanceOf(StorageException.class);
        assertThat(animals.findAll()).isEmpty(); assertThat(assets.findAll()).isEmpty();
        verify(storage,times(2)).delete(anyString());
    }
    @Test void bulkAnimalCatalogsAndSheetsSurviveWithdrawal() throws Exception {
        var f=careFixture(); var pair=animalPair("공용쿼카");
        service.createBulk(null,Map.of("active","true"),pair);
        var catalog=animals.findAll().stream().filter(a->a.getName().equals("공용쿼카")).findFirst().orElseThrow();
        service.createBulk(catalog.getId(),Map.of("active","true","probability_공용쿼카","100"),pair);
        var child=service.children(catalog.getId()).getFirst();
        var sheet=service.listAssets(catalog.getId()).getFirst(); var childSheet=service.listAssets(child.getId()).getFirst();
        withdrawalService.withdraw(f.member(),"회원탈퇴");
        assertThat(animals.findById(catalog.getId())).isPresent(); assertThat(animals.findById(child.getId())).isPresent();
        assertThat(assets.findById(sheet.getId())).isPresent(); assertThat(assets.findById(childSheet.getId())).isPresent();
        verify(storage,never()).delete(sheet.getObjectKey()); verify(storage,never()).delete(childSheet.getObjectKey());
    }
    @Test void animalSheetsUploadPreviewDownloadReplaceAndPreserveOldFilesOnFailure() throws Exception {
        UUID id=createAnimal("rabbit_sheet");
        byte[] json;
        try(var input=getClass().getResourceAsStream("/static/admin/templates/animal-spritesheet.json")){json=input.readAllBytes();}
        mvc.perform(get("/admin/templates/animal-spritesheet.json")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/templates/animal-spritesheet.json").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().bytes(json));
        var output=new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(384,240,BufferedImage.TYPE_INT_ARGB),"png",output);
        var image=new MockMultipartFile("file","rabbit.png","image/png",output.toByteArray());
        var metadata=new MockMultipartFile("json","rabbit.json","application/json",json);
        mvc.perform(multipart("/admin/animals/"+id+"/spritesheet").file(image).file(metadata).param("stage","1").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isForbidden());
        mvc.perform(multipart("/admin/animals/"+id+"/spritesheet").file(image).file(metadata).with(user(LOGIN).roles("ADMIN")).with(csrf()))
            .andExpect(redirectedUrl("/admin/animals/"+id+"#assets")).andExpect(flash().attributeExists("message"));
        var first=assets.findByAnimalIdAndGrowthStageAndAction(id,1,AnimalAction.SHEET).orElseThrow();
        assertThat(first.getFrameWidth()).isEqualTo(48); assertThat(first.getAnimationJson()).contains("WALK_LEFT");
        UUID visitor=clientAccounts.googleLogin(googleUser("shelter-sheet","shelter-sheet@example.com",true));
        when(storage.read(first.getObjectKey())).thenReturn(output.toByteArray());
        mvc.perform(get("/api/client/shelter/animals/"+id+"/image").header("Authorization","Bearer "+clientAccounts.issueSession(visitor)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.frameWidth").value(48))
            .andExpect(jsonPath("$.frameCount").value(1)).andExpect(jsonPath("$.startFrame").value(0));
        mvc.perform(get("/admin/animals/"+id).with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("JSON 양식 다운로드")))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("name=\"stage\""))))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("name=\"action\""))))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("성장 단계"))))
            .andExpect(content().string(containsString("data-animation-json=\"/admin/animals/assets/"+first.getId()+"/json\"")));
        mvc.perform(get("/admin/animals/assets/"+first.getId()+"/json").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(header().string("Content-Disposition",containsString("attachment")))
            .andExpect(jsonPath("$.standing.directions.length()").value(8)).andExpect(jsonPath("$.animations.WALK_LEFT.fps").value(8));
        mvc.perform(get("/admin/animals/assets/"+first.getId()+"/json").with(user("member").roles("USER")))
            .andExpect(status().isForbidden());
        String original=first.getObjectKey();
        clearInvocations(storage);
        var invalid=new MockMultipartFile("json","rabbit.json","application/json","{}".getBytes());
        mvc.perform(multipart("/admin/animals/"+id+"/spritesheet").file(image).file(invalid).param("stage","1").with(user(LOGIN).roles("ADMIN")).with(csrf()))
            .andExpect(flash().attributeExists("sheetError"));
        verifyNoInteractions(storage);
        assertThat(service.getAsset(first.getId()).getObjectKey()).isEqualTo(original);
        doThrow(new StorageException()).when(storage).upload(anyString(),any(byte[].class));
        mvc.perform(multipart("/admin/animals/"+id+"/spritesheet").file(image).file(metadata).param("stage","3").with(user(LOGIN).roles("ADMIN")).with(csrf()))
            .andExpect(flash().attributeExists("sheetError"));
        assertThat(service.getAsset(first.getId()).getObjectKey()).isEqualTo(original);
        verify(storage,never()).delete(original);
        doNothing().when(storage).upload(anyString(),any(byte[].class));
        mvc.perform(multipart("/admin/animals/"+id+"/spritesheet").file(image).file(metadata).param("stage","3").with(user(LOGIN).roles("ADMIN")).with(csrf()))
            .andExpect(flash().attributeExists("message"));
        assertThat(assets.count()).isEqualTo(1);
        assertThat(service.getAsset(first.getId()).getObjectKey()).isNotEqualTo(original);
        verify(storage).delete(original);
    }

    @Test void commonSheetReplacesALegacyLaterStageWithoutCreatingAnotherAsset() throws Exception {
        UUID id=createAnimal("common_sheet");
        String json;
        try(var input=getClass().getResourceAsStream("/static/admin/templates/animal-spritesheet.json")) {
            json=new String(input.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
        }
        var old=new AnimalAsset(id,2,AnimalAction.SHEET);
        old.replace("old-common-sheet",384,240,48,48,1,1,10);
        old.setAnimationJson(json);
        assets.saveAndFlush(old);
        var output=new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(384,240,BufferedImage.TYPE_INT_ARGB),"png",output);
        var image=new MockMultipartFile("file","rabbit.png","image/png",output.toByteArray());
        var metadata=new MockMultipartFile("json","rabbit.json","application/json",json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        mvc.perform(multipart("/admin/animals/"+id+"/spritesheet").file(image).file(metadata)
            .with(user(LOGIN).roles("ADMIN")).with(csrf())).andExpect(flash().attributeExists("message"));
        assertThat(assets.count()).isEqualTo(1);
        assertThat(service.listAssets(id).getFirst().getId()).isEqualTo(old.getId());
        assertThat(service.getAsset(old.getId()).getObjectKey()).isNotEqualTo("old-common-sheet");
        verify(storage).delete("old-common-sheet");
    }

    @Test void shelterListsOnlyActiveAnimalsAndAuthenticatedPreviewsWithoutCreatingVisits() throws Exception {
        UUID shown=createAnimal("shelter_rabbit");
        upload(shown,png(),"4");
        var asset=assets.findAll().getFirst();
        animals.saveAndFlush(new Animal("shelter_inactive","비활성 동물","설명",false));
        var noImage=animals.saveAndFlush(new Animal("shelter_empty","이미지 없는 동물","",true));
        UUID member=clientAccounts.googleLogin(googleUser("shelter-list","shelter-list@example.com",true));
        String token=clientAccounts.issueSession(member);
        clearInvocations(storage);
        mvc.perform(get("/api/client/shelter/animals")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/client/shelter/animals").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        verifyNoInteractions(storage);
        when(storage.read(asset.getObjectKey())).thenReturn(png().getBytes());
        mvc.perform(get("/api/client/shelter/animals/"+shown+"/image")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/client/shelter/animals/"+shown+"/image").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.frameCount").value(4)).andExpect(jsonPath("$.frameWidth").value(16));
        mvc.perform(get("/api/client/shelter/animals/"+noImage.getId()+"/image").header("Authorization","Bearer "+token))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/client/shelter/animals/"+UUID.randomUUID()+"/image").header("Authorization","Bearer "+token))
            .andExpect(status().isNotFound());
        assertThat(farms.count()).isZero();
    }

    @Test void adoptingStoresOwnedAnimalsAndKeepsOtherUsersAndInactiveAnimalsSeparate() throws Exception {
        UUID animal=createAnimal("adopt_rabbit");
        upload(animal,png(),"4");
        var asset=assets.findAll().getFirst();
        var inactive=animals.saveAndFlush(new Animal("disabled_rabbit","중지된 동물","",false));
        UUID member=clientAccounts.googleLogin(googleUser("adopt-owner","adopt-owner@example.com",true));
        UUID other=clientAccounts.googleLogin(googleUser("adopt-other","adopt-other@example.com",true));
        String token=clientAccounts.issueSession(member),stranger=clientAccounts.issueSession(other);
        mvc.perform(post("/api/client/shelter/animals/"+animal+"/adopt")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/client/shelter/animals/"+animal+"/adopt").header("Authorization","Bearer "+token))
            .andExpect(status().isGone());
        clientAccounts.createFarm(member,Map.of("name","입양농장"));
        clientAccounts.createFarm(other,Map.of("name","별도농장"));
        mvc.perform(post("/api/client/shelter/animals/"+inactive.getId()+"/adopt").header("Authorization","Bearer "+token))
            .andExpect(status().isGone());
        var drop = baskets.visit(member);
        var received = baskets.collect(member, com.tinydays.backend.service.farm.AnimalBasketService.sourceId(drop.arrivalAt()));
        for (int retry=0;retry<2;retry++) baskets.open(member,received.baskets().getFirst().id());
        assertThat(ownedAnimals.count()).isEqualTo(1);
        var owned=ownedAnimals.findAll().getFirst();
        mvc.perform(get("/api/client/farm/animals").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].ownedAnimalId").value(owned.getId().toString()));
        mvc.perform(get("/api/client/farm/animals").header("Authorization","Bearer "+stranger))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/client/farm/animals")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/client/shelter/animals").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        when(storage.read(asset.getObjectKey())).thenReturn(png().getBytes());
        mvc.perform(get("/api/client/farm/animals/"+owned.getId()+"/image").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.frameCount").value(4));
        mvc.perform(get("/api/client/farm/animals/"+owned.getId()+"/image").header("Authorization","Bearer "+stranger))
            .andExpect(status().isNotFound());
        var current=service.get(animal);
        service.update(animal,Map.of("version",Long.toString(current.getVersion()),"name","비활성 토끼"));
        mvc.perform(get("/api/client/shelter/animals").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/client/shelter/animals/"+animal+"/image").header("Authorization","Bearer "+token))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/client/farm/animals").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].active").value(false));
        mvc.perform(get("/api/client/farm/animals/"+owned.getId()+"/image").header("Authorization","Bearer "+token))
            .andExpect(status().isOk());
        mvc.perform(post("/admin/animals/"+animal+"/delete").with(user(LOGIN).roles("ADMIN")).with(csrf()))
            .andExpect(redirectedUrl("/admin/animals/"+animal)).andExpect(flash().attributeExists("error"));
        assertThat(animals.existsById(animal)).isTrue();
        assertThat(ownedAnimals.count()).isEqualTo(1);
    }

    @Test void animalsEntrustedAfterTheResetWaitForTheNextCycle() {
        var f=careFixture();
        intakeService.release(f.member(),f.owned(),"새로 맡긴 동물");
        assertThat(intakeService.list(f.member(),0)).isEmpty();
        assertThat(intakeService.adminList(0)).hasSize(1);
        assertThat(intakeService.adminList(0).getFirst().published()).isFalse();
    }
    @Test void shelterIntakesSelectThreeAndRemainStableUntilNextCycle() {
        var f=careFixture();
        var intake=intakeService;
        for(int i=0;i<5;i++) {
            var animal=ownedAnimals.saveAndFlush(new FarmAnimal(f.farm(),f.animal()));
            intake.release(f.member(),animal.getId(),"사유 "+i);
        }
        jdbc.update("update gm_shelter_intake set reg_dtm=?",Instant.now().minusSeconds(86400));
        jdbc.update("update gm_shelter_intake set published=true");
        var first=intake.list(f.member(),0);
        assertThat(first).hasSize(3);
        assertThat(first.stream().map(ShelterIntakeDtos.Entry::intakeId).distinct()).hasSize(3);
        assertThat(intake.list(f.member(),0)).isEqualTo(first);
        var extra=ownedAnimals.saveAndFlush(new FarmAnimal(f.farm(),f.animal()));
        intake.release(f.member(),extra.getId(),"다음 주기 후보");
        assertThat(intake.list(f.member(),0)).isEqualTo(first);
        var hidden=first.getFirst();
        intake.moderate(hidden.intakeId(),hidden.reason(),false,hidden.version());
        assertThat(intake.list(f.member(),0)).hasSize(2);
        assertThat(intake.adminList(0)).hasSize(6);
    }
    @Autowired ShelterIntakeService intakeService;
    @Autowired DailyShelterVisitorService dailyVisitors;
    @Test void concurrentFirstReadsKeepOneSelectionPerMember() throws Exception {
        var f=careFixture();
        for(int n=0;n<5;n++) {
            createAnimal("concurrent_visitor_"+n);
            var a=ownedAnimals.saveAndFlush(new FarmAnimal(f.farm(),f.animal()));
            intakeService.release(f.member(),a.getId(),"동시 조회 후보");
        }
        jdbc.update("update gm_shelter_intake set published=true,reg_dtm=?",Instant.now().minusSeconds(86400));
        UUID member=clientAccounts.googleLogin(googleUser("concurrent-selections","concurrent-selections@example.com",true));
        var start=new java.util.concurrent.CountDownLatch(1);
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(4)) {
            var tasks=new ArrayList<java.util.concurrent.Future<List<Object>>>();
            for(int n=0;n<4;n++) tasks.add(pool.submit(()->{start.await();return List.of(shelter.list(member),intakeService.state(member));}));
            start.countDown();
            var first=tasks.getFirst().get(20,java.util.concurrent.TimeUnit.SECONDS);
            for(var task:tasks) assertThat(task.get(20,java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(first);
        }
        for(String table:List.of("gm_shelter_daily_visitor","gm_shelter_daily_intake"))
            assertThat(jdbc.queryForObject("select count(*) from "+table+" where member_id=?",Integer.class,member)).isEqualTo(3);
    }
    @Test void expiredSessionsCannotCreatePersonalShelterSelectionsOrWithdraw() throws Exception {
        UUID member=clientAccounts.googleLogin(googleUser("expired-selections","expired-selections@example.com",true));
        String token=clientAccounts.issueSession(member);
        jdbc.update("update mb_member_session set expires_dtm=? where member_id=?",Instant.now().minusSeconds(1),member);
        for(String path:List.of("/api/client/shelter/animals","/api/client/shelter/intakes","/api/client/shelter/intakes/state"))
            mvc.perform(get(path).header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/client/me/withdraw").header("Authorization","Bearer "+token).contentType("application/json").content("{\"confirmation\":\"회원탈퇴\"}"))
            .andExpect(status().isUnauthorized());
        assertThat(members.existsById(member)).isTrue();
        for(String table:List.of("gm_shelter_visitor_day","gm_shelter_intake_day"))
            assertThat(jdbc.queryForObject("select count(*) from "+table+" where member_id=?",Integer.class,member)).isZero();
    }
    @Test void dailyVisitorsAreSelectedIndependentlyAndRefreshForTheNextDate() {
        var f=careFixture();
        var first=shelter.list(f.member());
        for(int n=0;n<4;n++) createAnimal("personal_visitor_"+n);
        UUID other=clientAccounts.googleLogin(googleUser("personal-visitors","personal-visitors@example.com",true));
        var second=shelter.list(other); // Personal selections also work before creating a farm.
        assertThat(first).hasSize(1);
        assertThat(second).hasSize(3).anyMatch(v->!v.id().equals(first.getFirst().id()));
        assertThat(shelter.list(f.member())).isEqualTo(first);
        assertThat(shelter.list(other)).isEqualTo(second);
        UUID otherOnly=second.stream().map(AnimalShelterService.Visitor::id).filter(id->!id.equals(f.animal())).findFirst().orElseThrow();
        assertThatThrownBy(()->shelter.adopt(f.member(),otherOnly)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        var today=intakeService.state(f.member()).visitDate();
        assertThat(dailyVisitors.visitors(f.member(),today.plusDays(1))).hasSize(3);
        assertThat(shelter.list(f.member())).isEqualTo(first);
    }
    @Test void emptyVisitorSelectionStaysEmptyUntilNextCycle() {
        UUID member=clientAccounts.googleLogin(googleUser("empty-visitors","empty-visitors@example.com",true));
        var date=intakeService.state(member).visitDate();
        assertThat(dailyVisitors.visitors(member,date)).isEmpty();
        createAnimal("later_visitor");
        assertThat(dailyVisitors.visitors(member,date)).isEmpty();
        assertThat(dailyVisitors.visitors(member,date.plusDays(1))).hasSize(1);
    }
    @Test void intakeSelectionsBelongToEachMemberAndBothClientEndpointsAgree() throws Exception {
        var f=careFixture();
        intakeService.release(f.member(),f.owned(),"첫 번째 동물");
        jdbc.update("update gm_shelter_intake set published=true,reg_dtm=?",Instant.now().minusSeconds(86400));
        var first=intakeService.state(f.member());
        for(int n=0;n<4;n++) {
            var a=ownedAnimals.saveAndFlush(new FarmAnimal(f.farm(),f.animal()));
            intakeService.release(f.member(),a.getId(),"추가 동물 "+n);
        }
        jdbc.update("update gm_shelter_intake set published=true,reg_dtm=?",Instant.now().minusSeconds(86400));
        UUID other=clientAccounts.googleLogin(googleUser("personal-intakes","personal-intakes@example.com",true));
        var second=intakeService.state(other);
        assertThat(first.entries()).hasSize(1);
        assertThat(second.entries()).hasSize(3);
        assertThat(second.canAdopt()).isFalse();
        assertThat(intakeService.state(f.member())).isEqualTo(first);
        assertThat(intakeService.list(other,0)).isEqualTo(second.entries());
        UUID otherOnly=second.entries().stream().map(ShelterIntakeDtos.Entry::intakeId)
            .filter(id->!id.equals(first.entries().getFirst().intakeId())).findFirst().orElseThrow();
        assertThatThrownBy(()->intakeService.adopt(f.member(),otherOnly)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        mvc.perform(get("/api/client/shelter/intakes").header("Authorization","Bearer "+f.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].intakeId").value(first.entries().getFirst().intakeId().toString()));
        assertThat(intakeService.adminList(0)).hasSize(5);
    }
    @Test void releasingAnimalRequiresOwnershipAndReasonAndSupportsModeration() throws Exception {
        var f=careFixture();
        String route="/api/client/shelter/intakes";
        String token="Bearer "+f.token();
        mvc.perform(post(route).header("Authorization",token).contentType("application/json").content("{\"id\":\""+f.owned()+"\",\"reason\":\" \"}"))
            .andExpect(status().isBadRequest());
        UUID other=clientAccounts.googleLogin(googleUser("release-other","release-other@example.com",true));
        clientAccounts.createFarm(other,Map.of("name","다른보호소"));
        String body="{\"id\":\""+f.owned()+"\",\"reason\":\"이사를 가게 되었어요.\"}";
        mvc.perform(post(route).header("Authorization","Bearer "+clientAccounts.issueSession(other)).contentType("application/json").content(body))
            .andExpect(status().isNotFound());
        for(int i=0;i<2;i++) mvc.perform(post(route).header("Authorization",token).contentType("application/json").content(body)).andExpect(status().isOk());
        assertThat(care.list(f.member())).isEmpty();
        assertThat(jdbc.queryForObject("select published from gm_shelter_intake",Boolean.class)).isFalse();
        jdbc.update("update gm_shelter_intake set published=true");
        assertThat(jdbc.queryForObject("select count(*) from gm_animal_collection where farm_id=?",Integer.class,f.farm())).isEqualTo(1);
        jdbc.update("update gm_shelter_intake set reg_dtm=?",Instant.now().minusSeconds(86400));
        mvc.perform(get(route).header("Authorization",token)).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].reason").value("이사를 가게 되었어요."));
        assertThatThrownBy(()->care.act(f.member(),f.owned(),"pet",null)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        UUID intake=jdbc.queryForObject("select intake_id from gm_shelter_intake",UUID.class);
        mvc.perform(get("/admin/shelter").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk());
        mvc.perform(post("/admin/shelter/"+intake).with(user(LOGIN).roles("ADMIN")).with(csrf())
                .param("reason","수정한 사유").param("version","0")).andExpect(status().is3xxRedirection());
        mvc.perform(get(route).header("Authorization",token)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post("/admin/shelter/"+intake).with(user(LOGIN).roles("ADMIN")).with(csrf())
                .param("reason","수정한 사유").param("published","true").param("version","1")).andExpect(status().is3xxRedirection());
        mvc.perform(get(route).header("Authorization",token)).andExpect(jsonPath("$[0].reason").value("수정한 사유"));
    }
    @Test void shelterSelectsOneBasicVisitorAndRejectsOtherAnimals() {
        var f=careFixture();
        UUID other=service.create(Map.of("code","another_visitor","name","다른 동물","active","true"));
        service.createChild(f.animal(),Map.of("code","visitor_child","name","하위 동물","active","true","probability","100"));
        var first=shelter.list(f.member());
        assertThat(first).hasSize(1);
        assertThat(first.getFirst().id()).isEqualTo(f.animal());
        for(int i=0;i<3;i++) assertThat(shelter.list(f.member()).getFirst().id()).isEqualTo(f.animal());
        assertThatThrownBy(()->shelter.adopt(f.member(),other)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(jdbc.queryForObject("select count(*) from gm_shelter_daily_visitor",Integer.class)).isEqualTo(1);
    }
    @Test void shelterAllowsTheSameBasicAnimalAgainInTheNextDailyCycle() {
        var f=careFixture();
        assertThat(shelter.list(f.member()).getFirst().owned()).isTrue();
        shelter.adopt(f.member(),f.animal());
        assertThat(ownedAnimals.findByFarmId(f.farm())).hasSize(1);
        jdbc.update("update gm_shelter_adoption set visit_date=? where farm_id=?",
            java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusDays(1),f.farm());
        assertThat(shelter.list(f.member()).getFirst().owned()).isFalse();
        shelter.adopt(f.member(),f.animal());
        assertThat(ownedAnimals.findByFarmId(f.farm())).hasSize(2);
        assertThat(shelter.list(f.member()).getFirst().owned()).isTrue();
        shelter.adopt(f.member(),f.animal());
        assertThat(ownedAnimals.findByFarmId(f.farm())).hasSize(2);
        assertThat(jdbc.queryForObject("select count(*) from gm_shelter_adoption where farm_id=?",Integer.class,f.farm())).isEqualTo(2);
    }
    @Test void simultaneousAdoptionOfTheSameAnimalCreatesOneOwnedRecord() throws Exception {
        UUID animal=createAnimal("adopt_race");
        UUID member=clientAccounts.googleLogin(googleUser("adopt-race","adopt-race@example.com",true));
        clientAccounts.createFarm(member,Map.of("name","동물농장"));
        var start=new java.util.concurrent.CountDownLatch(1);
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(4)) {
            var tasks=new ArrayList<java.util.concurrent.Future<Integer>>();
            for(int index=0;index<4;index++) tasks.add(executor.submit(()->{start.await();return shelter.adopt(member,animal).size();}));
            start.countDown();
            for(var task:tasks) assertThat(task.get(20,java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(1);
        }
        assertThat(ownedAnimals.count()).isEqualTo(1);
    }

    @Test void failedStorageUploadPreservesExistingAsset() throws Exception {
        UUID id = createAnimal("quokka");
        upload(id, png(), "4");
        String original = assets.findAll().getFirst().getObjectKey();
        doThrow(new StorageException()).when(storage).upload(anyString(), any(byte[].class));
        upload(id, png(), "4").andExpect(flash().attribute("assetError", containsString("저장소")));
        assertThat(assets.findAll().getFirst().getObjectKey()).isEqualTo(original);
        verify(storage, never()).delete(original);
        verify(storage).delete(argThat(key -> !key.equals(original)));
    }

    @Test void cannotDeleteAnotherAnimalsAssetAndCanDeleteOwnAnimal() throws Exception {
        UUID first = createAnimal("quokka"), second = createAnimal("rabbit");
        upload(first, png(), "4");
        UUID assetId = assets.findAll().getFirst().getId();
        mvc.perform(post("/admin/animals/" + second + "/assets/" + assetId + "/delete").with(user(LOGIN).roles("ADMIN")).with(csrf()))
            .andExpect(status().isNotFound());
        assertThat(assets.count()).isEqualTo(1);
        mvc.perform(post("/admin/animals/" + first + "/delete").with(user(LOGIN).roles("ADMIN")).with(csrf()))
            .andExpect(status().is3xxRedirection());
        assertThat(assets.count()).isZero();
        assertThat(animals.existsById(first)).isFalse();
    }

    @Test void bootstrapNeverOverwritesExistingAdmin() {
        String hash = admins.findByLoginId(LOGIN).orElseThrow().getPasswordHash();
        adminService.bootstrap(LOGIN, "Different-password-123!", "변경 시도");
        assertThat(admins.findByLoginId(LOGIN).orElseThrow().getPasswordHash()).isEqualTo(hash);
        admins.deleteAll();
        adminService.bootstrap("initial-admin", PASSWORD, "초기 관리자");
        var admin = admins.findByLoginId("initial-admin").orElseThrow();
        assertThat(encoder.matches(PASSWORD, admin.getPasswordHash())).isTrue();
        assertThat(admin.getPasswordHash()).isNotEqualTo(PASSWORD);
    }


    @Test void addedMenusRequireAdminAndCsrf() throws Exception {
        for (String section : List.of("structures", "maps", "members")) {
            String url = "/admin/" + section;
            mvc.perform(get(url)).andExpect(status().is3xxRedirection());
            mvc.perform(get(url).with(user("member").roles("USER"))).andExpect(status().isForbidden());
            mvc.perform(get(url).with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk());
            mvc.perform(post(section.equals("members") ? url + "/" + UUID.randomUUID() : url)
                .with(user(LOGIN).roles("ADMIN"))).andExpect(status().isForbidden());
        }
        mvc.perform(get("/admin").with(user(LOGIN).roles("ADMIN"))).andExpect(content().string(containsString("구조물 관리")))
            .andExpect(content().string(containsString("맵 관리"))).andExpect(content().string(containsString("사용자 관리")));
        mvc.perform(get("/admin/structures/" + UUID.randomUUID() + "/image")).andExpect(status().is3xxRedirection());
    }

    @Test void createsEditsSearchesAndDeletesStructureAndTile() throws Exception {
        for (String section : List.of("structures", "maps")) {
            String base = "/admin/" + section;
            mvc.perform(get(base + "/new").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk());
            mvc.perform(post(base).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("code", "wooden_asset")
                .param("name", "나무 에셋").param("active", "true")).andExpect(status().is3xxRedirection());
            var item = worldAssets.findAll().stream().filter(a -> a.getType().equals(WorldAssetService.typeFor(section))).findFirst().orElseThrow();
            mvc.perform(get(base + "/" + item.getId()).with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("PNG 에셋 등록 / 교체")));
            mvc.perform(get(base).param("keyword", "나무").with(user(LOGIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(containsString(item.getCode())));
            mvc.perform(post(base).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("code", "wooden_asset").param("name", "중복"))
                .andExpect(status().is3xxRedirection());
            assertThat(worldAssets.findAll()).extracting(WorldAsset::getCode).doesNotHaveDuplicates();
            mvc.perform(post(base + "/" + item.getId()).with(user(LOGIN).roles("ADMIN")).with(csrf())
                .param("name", "나무 수정").param("version", Long.toString(item.getVersion())))
                .andExpect(status().is3xxRedirection());
            assertThat(worldService.get(section, item.getId()).getName()).isEqualTo("나무 수정");
            assertThat(worldService.get(section, item.getId()).isActive()).isFalse();
            mvc.perform(post(base + "/" + item.getId()).with(user(LOGIN).roles("ADMIN")).with(csrf())
                .param("name", "오래된 수정").param("version", Long.toString(item.getVersion())))
                .andExpect(content().string(containsString("새로고침")));
            mvc.perform(post(base + "/" + item.getId() + "/delete").with(user(LOGIN).roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl(base));
            assertThat(worldAssets.existsById(item.getId())).isFalse();
        }
    }

    @Test void bulkTilesCreateNamesImagesAndCodesTogetherWithoutChangingTheDefault() throws Exception {
        var originalDefault=defaultFloor();
        mvc.perform(get("/admin/maps/bulk").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("multiple"))).andExpect(content().string(containsString("bulk-asset-preview")));
        mvc.perform(multipart("/admin/maps/bulk")
            .file(new MockMultipartFile("files","C:\\fakepath\\잔디.png","image/png",png().getBytes()))
            .file(new MockMultipartFile("files","돌길.PNG","image/png",png().getBytes()))
            .param("price","120").param("active","true").with(user(LOGIN).roles("ADMIN")).with(csrf()))
            .andExpect(redirectedUrl("/admin/maps")).andExpect(flash().attribute("message","2개 타일을 등록했어요."));
        var items=worldAssets.findAll().stream().filter(a->!a.getId().equals(originalDefault)).toList();
        assertThat(items).hasSize(2).extracting(WorldAsset::getName).containsExactlyInAnyOrder("잔디","돌길");
        assertThat(items).extracting(WorldAsset::getCode).doesNotHaveDuplicates();
        for(var item:items) {
            assertThat(item.getType()).isEqualTo("MAP_TILE"); assertThat(item.getPrice()).isEqualTo(120);
            assertThat(item.isActive()).isTrue(); assertThat(item.getObjectKey()).isNotBlank();
            assertThat(item.getFrameWidth()).isEqualTo(64); assertThat(item.getFrameHeight()).isEqualTo(16);
            assertThat(item.getFrameCount()).isEqualTo(1); assertThat(item.getFps()).isEqualTo(1);
            assertThat(jdbc.queryForObject("select count(*) from gm_floor_object where item_id=?",Integer.class,item.getId())).isEqualTo(1);
        }
        assertThat(worldAssets.findByDefaultTileTrue().orElseThrow().getId()).isEqualTo(originalDefault);
        mvc.perform(get("/admin/maps").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk());
    }
    @Test void bulkTilesValidateTheEntireSelectionBeforeWritingAndRequireAdminCsrf() throws Exception {
        var valid=new MockMultipartFile("files","잔디.png","image/png",png().getBytes());
        mvc.perform(multipart("/admin/maps/bulk").file(valid).param("price","0").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isForbidden());
        mvc.perform(get("/admin/maps/bulk")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/foods/bulk").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isNotFound());
        var invalid=new MockMultipartFile("files","잘못된.png","image/png",new byte[]{1,2,3});
        mvc.perform(multipart("/admin/maps/bulk").file(valid).file(invalid).param("price","0")
            .with(user(LOGIN).roles("ADMIN")).with(csrf()))
            .andExpect(status().isOk()).andExpect(content().string(containsString("data-admin-toast")));
        assertThat(worldAssets.findAll()).isEmpty(); verify(storage,never()).upload(anyString(),any(byte[].class));
        assertThatThrownBy(()->worldService.createBulk("maps",Map.of("price","0"),List.of())).hasMessageContaining("1~50");
        assertThatThrownBy(()->worldService.createBulk("maps",Map.of("price","0"),Collections.nCopies(51,valid))).hasMessageContaining("1~50");
        assertThatThrownBy(()->worldService.createBulk("maps",Map.of("price","-1"),List.of(valid))).hasMessageContaining("가격");
    }
    @Test void bulkTileStorageFailureRollsBackAllRowsAndCleansEveryAttemptedObject() throws Exception {
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        doAnswer(invocation->{if(calls.incrementAndGet()==2) throw new StorageException(); return null;})
            .when(storage).upload(anyString(),any(byte[].class));
        var first=new MockMultipartFile("files","첫째.png","image/png",png().getBytes());
        var second=new MockMultipartFile("files","둘째.png","image/png",png().getBytes());
        assertThatThrownBy(()->worldService.createBulk("maps",Map.of("price","0"),List.of(first,second))).isInstanceOf(StorageException.class);
        assertThat(worldAssets.findAll()).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from gm_floor_object",Integer.class)).isZero();
        verify(storage,times(2)).delete(anyString());
    }
    @Test void bulkTileCatalogAndImagesSurviveMemberWithdrawal() throws Exception {
        var f=careFixture();
        worldService.createBulk("maps",Map.of("price","0","active","true"),List.of(new MockMultipartFile("files","공용타일.png","image/png",png().getBytes())));
        var tile=worldAssets.findAll().getFirst();
        withdrawalService.withdraw(f.member(),"회원탈퇴");
        assertThat(worldAssets.findById(tile.getId())).isPresent();
        verify(storage,never()).delete(tile.getObjectKey());
        assertThat(worldService.get("maps",tile.getId()).getCode()).isEqualTo(tile.getCode());
    }
    @Test void bulkStructuresRegisterImagesAndSharedSettingsAndSurviveWithdrawal() throws Exception {
        var f=careFixture();
        mvc.perform(get("/admin/structures").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("/admin/structures/bulk")));
        mvc.perform(get("/admin/structures/bulk").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("구조물 여러 개 등록")));
        mvc.perform(multipart("/admin/structures/bulk")
            .file(new MockMultipartFile("files","가로등.png","image/png",png().getBytes()))
            .file(new MockMultipartFile("files","표지판.png","image/png",png().getBytes()))
            .param("price","250").param("active","true").with(user(LOGIN).roles("ADMIN")).with(csrf()))
            .andExpect(redirectedUrl("/admin/structures")).andExpect(flash().attribute("message","2개 구조물을 등록했어요."));
        var items=worldAssets.findAll();
        assertThat(items).hasSize(2).extracting(WorldAsset::getName).containsExactlyInAnyOrder("가로등","표지판");
        for(var item:items) {
            assertThat(item.getType()).isEqualTo("STRUCTURE"); assertThat(item.getCode()).startsWith("structure_");
            assertThat(item.getPrice()).isEqualTo(250); assertThat(item.isActive()).isTrue();
            assertThat(item.getObjectKey()).startsWith("world/structure/");
            assertThat(item.getFrameWidth()).isEqualTo(64); assertThat(item.getFrameHeight()).isEqualTo(16);
            assertThat(item.getFrameCount()).isEqualTo(1); assertThat(item.getFps()).isEqualTo(1);
            assertThat(jdbc.queryForObject("select count(*) from gm_decoration_object where item_id=?",Integer.class,item.getId())).isEqualTo(1);
        }
        assertThat(jdbc.queryForObject("select count(*) from gm_floor_object",Integer.class)).isZero();
        withdrawalService.withdraw(f.member(),"회원탈퇴");
        assertThat(worldAssets.findAll()).hasSize(2);
        for(var item:items) verify(storage,never()).delete(item.getObjectKey());
    }
    @Test void bulkStructuresRollBackAllRowsAndObjectsIfAnUploadFails() throws Exception {
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        doAnswer(invocation->{if(calls.incrementAndGet()==2) throw new StorageException(); return null;})
            .when(storage).upload(anyString(),any(byte[].class));
        mvc.perform(multipart("/admin/structures/bulk")
            .file(new MockMultipartFile("files","가로등.png","image/png",png().getBytes()))
            .file(new MockMultipartFile("files","표지판.png","image/png",png().getBytes()))
            .param("price","0").with(user(LOGIN).roles("ADMIN")).with(csrf()))
            .andExpect(status().isOk()).andExpect(content().string(containsString("data-admin-toast")));
        assertThat(worldAssets.findAll()).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from gm_decoration_object",Integer.class)).isZero();
        verify(storage,times(2)).delete(anyString());
    }
    @Test void bulkToysSaveSharedGradeAndIntimacyWithImagesWithoutAShopPrice() throws Exception {
        var f=careFixture();
        mvc.perform(get("/admin/toys").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("/admin/toys/bulk")));
        mvc.perform(get("/admin/toys/bulk").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("공통 등급")))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("name=\"price\""))));
        mvc.perform(multipart("/admin/toys/bulk")
            .file(new MockMultipartFile("files","공.png","image/png",png().getBytes()))
            .file(new MockMultipartFile("files","인형.png","image/png",png().getBytes()))
            .param("grade","희귀").param("intimacyGain","7").param("active","true").param("price","999")
            .with(user(LOGIN).roles("ADMIN")).with(csrf()))
            .andExpect(redirectedUrl("/admin/toys")).andExpect(flash().attribute("message","2개 장난감을 등록했어요."));
        var items=worldAssets.findAll(); assertThat(items).hasSize(2);
        assertThat(items).extracting(WorldAsset::getName).containsExactlyInAnyOrder("공","인형");
        assertThat(items).extracting(WorldAsset::getCode).doesNotHaveDuplicates();
        for(var item:items) {
            assertThat(item.getType()).isEqualTo("TOY"); assertThat(item.getCode()).startsWith("toy_");
            assertThat(item.getPrice()).isZero(); assertThat(item.isActive()).isTrue();
            assertThat(item.getObjectKey()).startsWith("world/toy/");
            assertThat(item.getFrameWidth()).isEqualTo(64); assertThat(item.getFrameHeight()).isEqualTo(16);
            assertThat(worldService.toyDefinition(item)).containsEntry("grade","희귀").containsEntry("intimacyGain","7");
        }
        withdrawalService.withdraw(f.member(),"회원탈퇴");
        assertThat(worldAssets.findAll()).hasSize(2);
        for(var item:items) verify(storage,never()).delete(item.getObjectKey());
    }
    @Test void bulkToysValidateSettingsAndRollBackAllUploadsOnStorageFailure() throws Exception {
        var first=new MockMultipartFile("files","공.png","image/png",png().getBytes());
        var second=new MockMultipartFile("files","인형.png","image/png",png().getBytes());
        mvc.perform(multipart("/admin/toys/bulk").file(first).with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isForbidden());
        assertThatThrownBy(()->worldService.createBulk("toys",Map.of("grade","전설"),List.of(first))).hasMessageContaining("등급");
        for(var invalid:List.of("0","101","1.5",""))
            assertThatThrownBy(()->worldService.createBulk("toys",Map.of("grade","일반","intimacyGain",invalid),List.of(first)))
                .hasMessageContaining("친밀도");
        verify(storage,never()).upload(anyString(),any(byte[].class));
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        doAnswer(invocation->{if(calls.incrementAndGet()==2) throw new StorageException(); return null;})
            .when(storage).upload(anyString(),any(byte[].class));
        assertThatThrownBy(()->worldService.createBulk("toys",Map.of("grade","명품","intimacyGain","10"),List.of(first,second)))
            .isInstanceOf(StorageException.class);
        assertThat(worldAssets.findAll()).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from gm_toy_item",Integer.class)).isZero();
        verify(storage,times(2)).delete(anyString());
    }
    @Test void worldSpritesUploadPreviewReplaceAndCleanUpOnDelete() throws Exception {
        for (String section : List.of("structures", "maps")) {
            UUID id = worldService.create(section, Map.of("code", "wood", "name", "나무", "active", "true"));
            uploadWorld(section, id, png(), "4").andExpect(status().is3xxRedirection());
            var first = worldService.get(section, id);
            String firstKey = first.getObjectKey();
            assertThat(first.getFrameCount()).isEqualTo(4);
            when(storage.read(firstKey)).thenReturn(png().getBytes());
            mvc.perform(get("/admin/" + section + "/" + id + "/image").with(user(LOGIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().contentType("image/png"));
            mvc.perform(get("/admin/" + section).with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("sprite-preview")));
            mvc.perform(get("/admin/" + section + "/" + id).with(user(LOGIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("원본 보기")));
            uploadWorld(section, id, png(), "1").andExpect(status().is3xxRedirection());
            String newKey = worldService.get(section, id).getObjectKey();
            assertThat(newKey).isNotEqualTo(firstKey); verify(storage).delete(firstKey);
            mvc.perform(post("/admin/" + section + "/" + id + "/delete").with(user(LOGIN).roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection());
            verify(storage).delete(newKey);
        }
    }

    @Test void farmFloorLoadsOnlyActiveUploadedOnePixelMapsForMembers() throws Exception {
        mvc.perform(get("/api/client/floor")).andExpect(status().isUnauthorized());
        UUID memberId = clientAccounts.googleLogin(googleUser("floor-sub", "floor@example.com", true));
        String token = clientAccounts.issueSession(memberId);
        mvc.perform(get("/api/client/floor").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.imageDataUrl").doesNotExist());
        byte[] bytes;
        try (var input = getClass().getResourceAsStream("/static/admin/tiles/grass-line.png")) {
            bytes = input.readAllBytes();
        }
        UUID id = worldService.create("maps", Map.of("code", "green01", "name", "바닥선", "active", "true", "defaultTile", "true"));
        var tileForm = Map.of("version", "0", "frameWidth", "64", "frameHeight", "3", "frameCount", "1", "fps", "1");
        var file = new MockMultipartFile("file", "floor.png", "image/png", bytes);
        worldService.upload("maps", id, tileForm, file);
        clientAccounts.createFarm(memberId, Map.of("name", "floorfarm"));
        UUID inactiveId = worldService.create("maps", Map.of("code", "inactive_floor", "name", "비활성"));
        worldService.upload("maps", inactiveId, tileForm, file);
        worldService.create("maps", Map.of("code", "no_file", "name", "파일 없음", "active", "true"));
        UUID structureId = worldService.create("structures", Map.of("code", "structure", "name", "구조물", "active", "true"));
        worldService.upload("structures", structureId, tileForm, file);
        String key = worldService.get("maps", id).getObjectKey();
        when(storage.read(key)).thenReturn(bytes);
        mvc.perform(get("/api/client/floor").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("바닥선"))
            .andExpect(jsonPath("$.imageDataUrl").value("data:image/png;base64," + Base64.getEncoder().encodeToString(bytes)));
        when(storage.read(key)).thenThrow(new StorageException());
        mvc.perform(get("/api/client/floor").header("Authorization", "Bearer " + token))
            .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.message").exists());
    }

    @Test void threePixelGrassTileCanBeDownloadedUploadedAndStored() throws Exception {
        byte[] bytes;
        try (var input = getClass().getResourceAsStream("/static/admin/tiles/grass-line.png")) {
            bytes = input.readAllBytes();
        }
        var image = ImageIO.read(new java.io.ByteArrayInputStream(bytes));
        assertThat(image.getWidth()).isEqualTo(64);
        assertThat(image.getHeight()).isEqualTo(3);
        assertThat(image.getRGB(0, 0)).isEqualTo(0xff6e8e52);
        mvc.perform(get("/admin/tiles/grass-line.png").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().bytes(bytes));
        UUID id = worldService.create("maps", Map.of("code", "grass_line", "name", "초록 바닥선"));
        mvc.perform(get("/admin/maps/" + id).with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("초록색 3px 선 타일 다운로드")));
        mvc.perform(multipart("/admin/maps/" + id + "/asset").file(new MockMultipartFile("file", "grass-line.png", "image/png", bytes))
            .param("version", "0").param("frameWidth", "64").param("frameHeight", "3")
            .param("frameCount", "1").param("fps", "1").with(user(LOGIN).roles("ADMIN")).with(csrf()))
            .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        var asset = worldService.get("maps", id);
        assertThat(asset.getFrameWidth()).isEqualTo(64);
        assertThat(asset.getFrameHeight()).isEqualTo(3);
        assertThat(asset.getObjectKey()).startsWith("world/map_tile/");
        verify(storage).upload(eq(asset.getObjectKey()), any(byte[].class));
    }

    @Test void worldAssetsRejectInvalidFilesStaleVersionsAndWrongSection() throws Exception {
        UUID id = worldService.create("structures", Map.of("code", "sign", "name", "표지판"));
        uploadWorld("structures", id, new MockMultipartFile("file", "bad.png", "image/png", "not png".getBytes()), "1")
            .andExpect(flash().attribute("assetError", containsString("PNG")));
        uploadWorld("structures", id, png(), "5").andExpect(flash().attribute("assetError", containsString("프레임")));
        assertThat(worldService.get("structures", id).getObjectKey()).isNull();
        verifyNoInteractions(storage);
        mvc.perform(get("/admin/maps/" + id).with(user(LOGIN).roles("ADMIN"))).andExpect(status().isNotFound());
        mvc.perform(get("/admin/maps/" + id + "/image").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isNotFound());
        mvc.perform(post("/admin/maps/" + id + "/delete").with(user(LOGIN).roles("ADMIN")).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(multipart("/admin/structures/" + id + "/asset").file(png()).param("version", "-1")
            .param("frameWidth", "16").param("frameHeight", "16").param("frameCount", "4").param("fps", "6")
            .with(user(LOGIN).roles("ADMIN")).with(csrf())).andExpect(flash().attribute("assetError", containsString(" 새로고침")));
        assertThat(worldAssets.existsById(id)).isTrue();
    }

    @Test void failedWorldUploadPreservesOldImageAndCleansNewObject() throws Exception {
        UUID id = worldService.create("maps", Map.of("code", "grass", "name", "잔디"));
        uploadWorld("maps", id, png(), "4");
        String oldKey = worldService.get("maps", id).getObjectKey();
        doThrow(new StorageException()).when(storage).upload(anyString(), any(byte[].class));
        uploadWorld("maps", id, png(), "4").andExpect(flash().attribute("assetError", containsString("저장소")));
        assertThat(worldService.get("maps", id).getObjectKey()).isEqualTo(oldKey);
        verify(storage, never()).delete(oldKey);
        verify(storage).delete(argThat(key -> !key.equals(oldKey)));
    }

    @Test void membersCanBeSearchedEditedSuspendedAndReactivatedWithoutChangingEmail() throws Exception {
        var member = members.saveAndFlush(new Member(" Player@Example.com ", "쿼카집사"));
        var farm = new Farm(member.getId(), "원래농장");
        farm.earnPoints(5_000);
        farm.earnExperience(150_000);
        farm = farms.saveAndFlush(farm);
        mvc.perform(get("/admin/members").param("keyword", "쿼카").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("player@example.com")));
        mvc.perform(get("/admin/members/" + member.getId()).with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("마지막 로그인")))
            .andExpect(content().string(containsString("원래농장")))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("name=\"nickname\""))));
        mvc.perform(post("/admin/members/" + member.getId()).with(user(LOGIN).roles("ADMIN")).with(csrf())
            .param("version", Long.toString(member.getVersion())).param("farmVersion", Long.toString(farm.getVersion()))
            .param("farmName", "새농장").param("status", "SUSPENDED")
            .param("email", "attacker@example.com").param("role", "ADMIN")).andExpect(status().is3xxRedirection());
        var changed = members.findById(member.getId()).orElseThrow();
        assertThat(changed.getEmail()).isEqualTo("player@example.com"); assertThat(changed.isActive()).isFalse();
        assertThat(changed.getNickname()).isEqualTo("쿼카집사");
        var changedFarm = farms.findByMemberId(member.getId()).orElseThrow();
        assertThat(changedFarm.getName()).isEqualTo("새농장");
        assertThat(changedFarm.getPoints()).isEqualTo(5_000);
        assertThat(changedFarm.getGrade()).isEqualTo(FarmGrade.TREE);
        mvc.perform(get("/admin/members").param("status", "ACTIVE").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(containsString("player@example.com"))));
        mvc.perform(get("/admin/members").param("status", "SUSPENDED").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("player@example.com")));
        mvc.perform(post("/admin/members/" + member.getId()).with(user(LOGIN).roles("ADMIN")).with(csrf())
            .param("version", Long.toString(changed.getVersion())).param("farmVersion", Long.toString(changedFarm.getVersion()))
            .param("farmName", "새농장").param("status", "ACTIVE"))
            .andExpect(status().is3xxRedirection());
        assertThat(members.findById(member.getId()).orElseThrow().isActive()).isTrue();
        assertThat(clientAccounts.profile(member.getId()).get("farmName")).isEqualTo("새농장");
    }

    @Test void memberValidationAndStaleEditsPreserveStoredState() throws Exception {
        var member = members.saveAndFlush(new Member("player@example.com", "집사"));
        farms.saveAndFlush(new Farm(member.getId(), "기존농장"));
        String url = "/admin/members/" + member.getId();
        mvc.perform(post(url).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("version", "-1")
            .param("farmName", "잘못된 수정").param("status", "SUSPENDED"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("새로고침")));
        mvc.perform(post(url).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("version", "0")
            .param("farmVersion", "0").param("farmName", "").param("status", "ACTIVE"))
            .andExpect(content().string(containsString("농장 이름은 1~10자")));
        mvc.perform(post(url).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("version", "0")
            .param("farmVersion", "-1").param("farmName", "변경시도").param("status", "SUSPENDED"))
            .andExpect(content().string(containsString("새로고침")));
        mvc.perform(post(url).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("version", "0")
            .param("farmVersion", "0").param("farmName", "가".repeat(11)).param("status", "ACTIVE"))
            .andExpect(content().string(containsString("농장 이름은 1~10자")));
        mvc.perform(post(url).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("version", "0")
            .param("farmName", "농장").param("status", "ADMIN")).andExpect(content().string(containsString("이용 상태를 선택")));
        assertThat(members.findById(member.getId()).orElseThrow().getNickname()).isEqualTo("집사");
        assertThat(members.findById(member.getId()).orElseThrow().isActive()).isTrue();
        assertThat(farms.findByMemberId(member.getId()).orElseThrow().getName()).isEqualTo("기존농장");
        mvc.perform(get("/admin/members/" + UUID.randomUUID()).with(user(LOGIN).roles("ADMIN"))).andExpect(status().isNotFound());
    }

    @Test void memberWithoutFarmCanChangeStatusWithoutCreatingFarm() throws Exception {
        var member = members.saveAndFlush(new Member("no-farm@example.com", "농장주"));
        String url = "/admin/members/" + member.getId();
        mvc.perform(get(url).with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("농장 미등록")));
        mvc.perform(post(url).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("version", "0")
            .param("farmName", "자동생성시도").param("status", "SUSPENDED"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("농장을 생성한 후")));
        mvc.perform(post(url).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("version", "0")
            .param("status", "SUSPENDED")).andExpect(status().is3xxRedirection());
        assertThat(members.findById(member.getId()).orElseThrow().isActive()).isFalse();
        assertThat(farms.findByMemberId(member.getId())).isEmpty();
    }

    private org.springframework.test.web.servlet.ResultActions uploadWorld(String section, UUID id, MockMultipartFile file, String count) throws Exception {
        return mvc.perform(multipart("/admin/" + section + "/" + id + "/asset").file(file)
            .param("version", Long.toString(worldService.get(section, id).getVersion()))
            .param("frameWidth", "16").param("frameHeight", "16").param("frameCount", count).param("fps", "6")
            .with(user(LOGIN).roles("ADMIN")).with(csrf()));
    }


    @Test void removedSetupLoginAndItsOldSessionAreRejected() throws Exception {
        mvc.perform(formLogin("/admin/login").user("loginId", "1234").password("1234"))
            .andExpect(redirectedUrl("/admin/login?error"));
        mvc.perform(get("/admin/accounts").with(user("1234").roles("ADMIN", "TEMP_MASTER")))
            .andExpect(redirectedUrl("/admin/login?expired"));
        admins.deleteAll();
        mvc.perform(formLogin("/admin/login").user("loginId", "1234").password("1234"))
            .andExpect(redirectedUrl("/admin/login?error"));
        assertThat(admins.count()).isZero();
    }

    @Test void registeredAdminCanRegisterAnotherAdminWhoCanLogin() throws Exception {
        var session = adminSession();
        mvc.perform(post("/admin/accounts").session(session).with(csrf()).param("loginId", "real-admin")
            .param("displayName", "운영 관리자").param("password", PASSWORD)).andExpect(status().is3xxRedirection());
        var account = admins.findByLoginId("real-admin").orElseThrow();
        assertThat(account.getPasswordHash()).isNotEqualTo(PASSWORD);
        assertThat(encoder.matches(PASSWORD, account.getPasswordHash())).isTrue();
        mvc.perform(get("/admin/accounts/" + account.getId()).session(session)).andExpect(status().isOk())
            .andExpect(content().string(containsString("새 비밀번호"))).andExpect(content().string(org.hamcrest.Matchers.not(containsString(account.getPasswordHash()))));
        mvc.perform(get("/admin/accounts").session(session).param("keyword", "운영"))
            .andExpect(content().string(containsString("real-admin")));
        mvc.perform(post("/admin/logout").session(session).with(csrf()));
        var login = mvc.perform(formLogin("/admin/login").user("loginId", "real-admin").password(PASSWORD))
            .andExpect(redirectedUrl("/admin")).andReturn();
        var realSession = (org.springframework.mock.web.MockHttpSession) login.getRequest().getSession(false);
        mvc.perform(get("/admin/accounts").session(realSession)).andExpect(status().isOk())
            .andExpect(content().string(containsString("운영 관리자")));
        assertThat(admins.findByLoginId("real-admin").orElseThrow().getLastLoginAt()).isNotNull();
        assertThat(admins.findByLoginId("1234")).isEmpty();
    }

    @Test void realAdminsCanResetPasswordsAndSuspendOtherAdmins() throws Exception {
        UUID id = adminService.create(Map.of("loginId", "second-admin", "displayName", "두 번째", "password", PASSWORD));
        String original = adminService.get(id).getPasswordHash();
        String url = "/admin/accounts/" + id;
        mvc.perform(post(url).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("version", "0")
            .param("displayName", "이름 변경").param("status", "ACTIVE").param("password", ""))
            .andExpect(redirectedUrl(url));
        assertThat(adminService.get(id).getPasswordHash()).isEqualTo(original);
        String replacement = "Replaced-password-123!";
        mvc.perform(post(url).with(user(LOGIN).roles("ADMIN")).with(csrf())
            .param("version", Long.toString(adminService.get(id).getVersion())).param("displayName", "이름 변경")
            .param("status", "ACTIVE").param("password", replacement)).andExpect(redirectedUrl(url));
        mvc.perform(formLogin("/admin/login").user("loginId", "second-admin").password(PASSWORD))
            .andExpect(redirectedUrl("/admin/login?error"));
        var login = mvc.perform(formLogin("/admin/login").user("loginId", "second-admin").password(replacement))
            .andExpect(redirectedUrl("/admin")).andReturn();
        var session = (org.springframework.mock.web.MockHttpSession) login.getRequest().getSession(false);
        mvc.perform(post(url).with(user(LOGIN).roles("ADMIN")).with(csrf())
            .param("version", Long.toString(adminService.get(id).getVersion())).param("displayName", "이름 변경")
            .param("status", "SUSPENDED")).andExpect(redirectedUrl(url));
        mvc.perform(get("/admin/accounts").session(session)).andExpect(redirectedUrl("/admin/login?expired"));
        mvc.perform(formLogin("/admin/login").user("loginId", "second-admin").password(replacement))
            .andExpect(redirectedUrl("/admin/login?error"));
        mvc.perform(post(url).with(user(LOGIN).roles("ADMIN")).with(csrf())
            .param("version", Long.toString(adminService.get(id).getVersion())).param("displayName", "복구")
            .param("status", "ACTIVE")).andExpect(redirectedUrl(url));
        mvc.perform(formLogin("/admin/login").user("loginId", "second-admin").password(replacement))
            .andExpect(redirectedUrl("/admin"));
    }

    @Test void adminManagementRejectsWeakPasswordSelfSuspensionAndStaleEdits() throws Exception {
        var session = adminSession();
        mvc.perform(post("/admin/accounts").session(session).with(csrf()).param("loginId", "new-admin")
            .param("displayName", "운영").param("password", "weak-pass"))
            .andExpect(content().string(containsString("12자 이상")))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("weak-pass"))));
        mvc.perform(post("/admin/accounts").session(session).with(csrf()).param("loginId", LOGIN)
            .param("displayName", "중복").param("password", PASSWORD))
            .andExpect(content().string(containsString("이미 사용 중인")));
        var account = admins.findByLoginId(LOGIN).orElseThrow();
        String url = "/admin/accounts/" + account.getId();
        mvc.perform(post(url).with(user(LOGIN).roles("ADMIN")).with(csrf())
            .param("version", Long.toString(account.getVersion())).param("displayName", "나")
            .param("status", "SUSPENDED")).andExpect(content().string(containsString("본인은 중지할 수 없습니다")));
        mvc.perform(post(url).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("version", "-1")
            .param("displayName", "이전 화면").param("status", "ACTIVE"))
            .andExpect(content().string(containsString("새로고침")));
        assertThat(adminService.get(account.getId()).isActive()).isTrue();
        assertThat(adminService.get(account.getId()).getDisplayName()).isEqualTo("테스트 관리자");
        mvc.perform(get("/admin/accounts")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/accounts").with(user("member").roles("USER"))).andExpect(status().isForbidden());
        mvc.perform(post("/admin/accounts").session(session)).andExpect(status().isForbidden());
        assertThat(admins.count()).isEqualTo(1);
    }

    private org.springframework.mock.web.MockHttpSession adminSession() throws Exception {
        return (org.springframework.mock.web.MockHttpSession) mvc.perform(formLogin("/admin/login")
            .user("loginId", LOGIN).password(PASSWORD)).andExpect(redirectedUrl("/admin")).andReturn().getRequest().getSession(false);
    }


    @Test void defaultTileSelectionSwitchesAndGrantsAnyActiveMapRegardlessOfFrames() throws Exception {
        UUID first=worldService.create("maps",Map.of("code","first_default","name","첫 기본","active","true","defaultTile","true"));
        UUID second=worldService.create("maps",Map.of("code","animated_floor","name","움직이는 바닥","active","true","defaultTile","true"));
        assertThat(worldService.get("maps",first).isDefaultTile()).isFalse();
        assertThat(worldService.get("maps",second).isDefaultTile()).isTrue();
        worldService.upload("maps",second,Map.of("version","0","frameWidth","16","frameHeight","16","frameCount","4","fps","6"),png());
        UUID memberId=clientAccounts.googleLogin(googleUser("default-frames","default-frames@example.com",true));
        clientAccounts.createFarm(memberId,Map.of("name","애니농장"));
        var farm=farms.findByMemberId(memberId).orElseThrow();
        assertThat(farm.getEquippedMapAssetId()).isEqualTo(second);
        assertThat(tileInventory.existsByFarmIdAndWorldAssetId(farm.getId(),second)).isTrue();
        when(storage.read(worldService.get("maps",second).getObjectKey())).thenReturn(png().getBytes());
        mvc.perform(get("/api/client/floor").header("Authorization","Bearer "+clientAccounts.issueSession(memberId)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.frameCount").value(4))
            .andExpect(jsonPath("$.frameHeight").value(16)).andExpect(jsonPath("$.fps").value(6));
        mvc.perform(get("/admin/maps/"+second).with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("기본 제공 타일")));
    }

    @Test void inactiveDefaultTileIsNotGrantedAndDoesNotBlockFarmCreation() throws Exception {
        worldService.create("maps",Map.of("code","disabled_default","name","비활성 기본","defaultTile","true"));
        UUID memberId=clientAccounts.googleLogin(googleUser("disabled-default","disabled-default@example.com",true));
        clientAccounts.createFarm(memberId,Map.of("name","기본농장"));
        var farm=farms.findByMemberId(memberId).orElseThrow();
        assertThat(farm.getEquippedMapAssetId()).isNull();
        assertThat(tileInventory.findAllByFarmId(farm.getId())).isEmpty();
    }

    @Test void defaultTileCanBeGrantedBeforeImageUpload() throws Exception {
        UUID tile=worldService.create("maps",Map.of("code","new_default","name","새 기본","active","true","defaultTile","true"));
        UUID memberId=clientAccounts.googleLogin(googleUser("new-default","new-default@example.com",true));
        clientAccounts.createFarm(memberId,Map.of("name","기본농장"));
        assertThat(farms.findByMemberId(memberId).orElseThrow().getEquippedMapAssetId()).isEqualTo(tile);
        mvc.perform(get("/api/client/floor").header("Authorization","Bearer "+clientAccounts.issueSession(memberId)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.imageDataUrl").doesNotExist());
    }

    @Test void defaultFloorIsGrantedOnceAndOnlyOneOwnedFloorCanBeEquipped() throws Exception {
        UUID green = defaultFloor();
        UUID memberId = clientAccounts.googleLogin(googleUser("tile-owner", "tile-owner@example.com", true));
        clientAccounts.createFarm(memberId, Map.of("name", "기본농장"));
        clientAccounts.createFarm(memberId, Map.of("name", "재요청"));
        var farm = farms.findByMemberId(memberId).orElseThrow();
        assertThat(farm.getEquippedMapAssetId()).isEqualTo(green);
        assertThat(tileInventory.findAllByFarmId(farm.getId())).hasSize(1);
        String token = clientAccounts.issueSession(memberId);
        mvc.perform(get("/api/client/farm/tiles").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].code").value(worldService.get("maps",green).getCode()))
            .andExpect(jsonPath("$[0].category").value("FLOOR")).andExpect(jsonPath("$[0].equipped").value(true));
        UUID other = worldService.create("maps", Map.of("code", "other_floor", "name", "다른바닥", "active", "true"));
        byte[] bytes;
        try(var input=getClass().getResourceAsStream("/static/admin/tiles/grass-line.png")){bytes=input.readAllBytes();}
        worldService.upload("maps", other, Map.of("version","0","frameWidth","64","frameHeight","3","frameCount","1","fps","1"),
            new MockMultipartFile("file","floor.png","image/png",bytes));
        mvc.perform(post("/api/client/farm/tiles/" + other + "/equip").header("Authorization", "Bearer " + token))
            .andExpect(status().isForbidden());
        assertThat(farms.findByMemberId(memberId).orElseThrow().getEquippedMapAssetId()).isEqualTo(green);
        tileInventory.saveAndFlush(new FarmInventoryItem(farm.getId(), other));
        mvc.perform(post("/api/client/farm/tiles/" + other + "/equip").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.equipped == true)]",org.hamcrest.Matchers.hasSize(1)));
        assertThat(farms.findByMemberId(memberId).orElseThrow().getEquippedMapAssetId()).isEqualTo(other);
        mvc.perform(post("/api/client/farm/tiles/" + green + "/equip").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.equipped == true)]",org.hamcrest.Matchers.hasSize(1)));
        assertThat(tileInventory.findAllByFarmId(farm.getId())).hasSize(2);
        assertThatThrownBy(() -> worldService.delete("maps", green)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void farmCanBeCreatedWithoutDefaultTile() throws Exception {
        UUID memberId = clientAccounts.googleLogin(googleUser("missing-tile", "missing-tile@example.com", true));
        String token = clientAccounts.issueSession(memberId);
        mvc.perform(post("/api/client/farm").header("Authorization", "Bearer " + token).contentType("application/json")
            .content("{\"name\":\"테스트\"}")).andExpect(status().isOk());
        assertThat(farms.findByMemberId(memberId)).isPresent();
        assertThat(tileInventory.count()).isZero();
    }

    @Test void farmPointsPersistAndConcurrentStaleChangesAreRejected() throws Exception {
        defaultFloor();
        UUID memberId = clientAccounts.googleLogin(googleUser("points-sub", "points@example.com", true));
        clientAccounts.createFarm(memberId, Map.of("name", "포인트농장", "points", "999999"));
        assertThat(farms.findByMemberId(memberId).orElseThrow().getPoints()).isZero();
        var farm = farms.findByMemberId(memberId).orElseThrow();
        var staleFarm = farms.findByMemberId(memberId).orElseThrow();
        farm.earnPoints(10_000);
        farm.earnExperience(150_000);
        farms.saveAndFlush(farm);
        staleFarm.earnPoints(100);
        assertThatThrownBy(() -> farms.saveAndFlush(staleFarm))
            .isInstanceOf(org.springframework.orm.ObjectOptimisticLockingFailureException.class);
        farm = farms.findByMemberId(memberId).orElseThrow();
        farm.spendPoints(10_000);
        farms.saveAndFlush(farm);
        String token = clientAccounts.issueSession(memberId);
        mvc.perform(get("/api/client/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.points").value("0"))
            .andExpect(jsonPath("$.totalEarnedPoints").value("10000"))
            .andExpect(jsonPath("$.farmGrade").value("TREE"));
    }

    @Test void farmNamesRejectDuplicatesOnCreationAndAdminRename() throws Exception {
        UUID firstId=clientAccounts.googleLogin(googleUser("name-first","name-first@example.com",true));
        UUID secondId=clientAccounts.googleLogin(googleUser("name-second","name-second@example.com",true));
        clientAccounts.createFarm(firstId,Map.of("name","유일농장"));
        String token=clientAccounts.issueSession(secondId);
        mvc.perform(post("/api/client/farm").header("Authorization","Bearer "+token).contentType("application/json")
            .content("{\"name\":\"  유일농장  \"}"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("이미 사용 중인 농장명입니다."));
        assertThat(farms.findByMemberId(secondId)).isEmpty();
        assertThatThrownBy(()->farms.saveAndFlush(new Farm(secondId,"유일농장")))
            .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        clientAccounts.createFarm(secondId,Map.of("name","둘째농장"));
        var member=members.findById(secondId).orElseThrow();
        var farm=farms.findByMemberId(secondId).orElseThrow();
        mvc.perform(post("/admin/members/"+secondId).with(user(LOGIN).roles("ADMIN")).with(csrf())
            .param("version",Long.toString(member.getVersion())).param("farmVersion",Long.toString(farm.getVersion()))
            .param("farmName","유일농장").param("status","SUSPENDED"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("이미 사용 중인 농장명입니다.")));
        assertThat(farms.findByMemberId(secondId).orElseThrow().getName()).isEqualTo("둘째농장");
        assertThat(members.findById(secondId).orElseThrow().isActive()).isTrue();
        mvc.perform(post("/admin/members/"+secondId).with(user(LOGIN).roles("ADMIN")).with(csrf())
            .param("version",Long.toString(member.getVersion())).param("farmVersion",Long.toString(farm.getVersion()))
            .param("farmName","둘째농장").param("status","ACTIVE"))
            .andExpect(status().is3xxRedirection());
        assertThat(clientAccounts.createFarm(firstId,Map.of("name","유일농장")).get("farmName")).isEqualTo("유일농장");
    }

    @Test void farmNameAcceptsTenCharactersAndRejectsEleven() throws Exception {
        defaultFloor();
        UUID memberId = clientAccounts.googleLogin(googleUser("farm-limit", "farm-limit@example.com", true));
        String token = clientAccounts.issueSession(memberId);
        String name = "가".repeat(10);
        mvc.perform(post("/api/client/farm").header("Authorization", "Bearer " + token).contentType("application/json")
            .content("{\"name\":\"" + name + "가\"}")).andExpect(status().isBadRequest());
        assertThat(farms.count()).isZero();
        mvc.perform(post("/api/client/farm").header("Authorization", "Bearer " + token).contentType("application/json")
            .content("{\"name\":\"" + name + "\"}")).andExpect(status().isOk())
            .andExpect(jsonPath("$.farmName").value(name));
    }

    @Test void googleMemberFirstLoginCreatesOnlyAccountThenFarmNamePersists() throws Exception {
        defaultFloor();
        UUID memberId=clientAccounts.googleLogin(googleUser("first-sub","first@example.com",true));
        assertThat(farms.count()).isZero();
        String token=clientAccounts.issueSession(memberId);
        mvc.perform(get("/api/client/me").header("Authorization","Bearer "+token)).andExpect(status().isOk())
            .andExpect(jsonPath("$.authenticated").value(true)).andExpect(jsonPath("$.farmName").doesNotExist());
        mvc.perform(post("/api/client/farm").header("Authorization","Bearer "+token).contentType("application/json")
            .content("{\"name\":\"  쿼카의 농장  \",\"grade\":\"PARADISE\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.farmName").value("쿼카의 농장"))
            .andExpect(jsonPath("$.farmGrade").value("SEED")).andExpect(jsonPath("$.farmGradeName").value("씨앗"));
        assertThat(farms.findByMemberId(memberId).orElseThrow().getGrade()).isEqualTo(FarmGrade.SEED);
        mvc.perform(post("/api/client/farm").header("Authorization","Bearer "+token).contentType("application/json")
            .content("{\"name\":\"중복 요청\"}")).andExpect(jsonPath("$.farmName").value("쿼카의 농장"));
        assertThat(clientAccounts.googleLogin(googleUser("first-sub","first@example.com",true))).isEqualTo(memberId);
        assertThat(clientAccounts.profile(memberId).get("farmName")).isEqualTo("쿼카의 농장");
        mvc.perform(get("/api/client/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.farmGrade").value("SEED"))
            .andExpect(jsonPath("$.farmGradeName").value("씨앗"));
        assertThat(members.count()).isEqualTo(1); assertThat(socials.count()).isEqualTo(1); assertThat(farms.count()).isEqualTo(1);
        assertThat(members.findById(memberId).orElseThrow().getLastLoginAt()).isNotNull();
        assertThat(clientSessions.findAll().getFirst()).extracting("tokenHash").isNotEqualTo(token);
    }

    @Test void bearerAuthenticationChecksSuspensionExpiryAndLogout() throws Exception {
        UUID id=clientAccounts.googleLogin(googleUser("session-sub","session@example.com",true));
        String token=clientAccounts.issueSession(id);
        mvc.perform(get("/api/client/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/client/me").header("Authorization","Bearer invalid")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/client/farm").header("Authorization","Bearer "+token).contentType("application/json").content("{\"name\":\"   \"}"))
            .andExpect(status().isBadRequest());
        var member=members.findById(id).orElseThrow();member.update("정지 사용자",false);members.saveAndFlush(member);
        mvc.perform(get("/api/client/me").header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());
        assertThatThrownBy(()->clientAccounts.googleLogin(googleUser("session-sub","session@example.com",true))).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        member=members.findById(id).orElseThrow();member.update("복구 사용자",true);members.saveAndFlush(member);
        var session=clientSessions.findAll().getFirst();org.springframework.test.util.ReflectionTestUtils.setField(session,"expiresAt",Instant.now().minusSeconds(1));clientSessions.saveAndFlush(session);
        mvc.perform(get("/api/client/me").header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());
        String fresh=clientAccounts.issueSession(id);
        mvc.perform(post("/api/client/logout").header("Authorization","Bearer "+fresh).contentType("application/json").content("{}"))
            .andExpect(status().isNoContent());
        mvc.perform(get("/api/client/me").header("Authorization","Bearer "+fresh)).andExpect(status().isUnauthorized());
    }

    @Test void desktopHandoffRequiresProofAndIsConsumedOnlyOnce() throws Exception {
        UUID memberId=clientAccounts.googleLogin(googleUser("handoff-sub","handoff@example.com",true));
        String verifier="a".repeat(43);
        UUID attempt=desktopLogins.create(ClientAccountService.hash(verifier));
        desktopLogins.begin(attempt);
        mvc.perform(post("/api/client/login-attempts/"+attempt+"/exchange").contentType("application/json").content("{\"verifier\":\""+"b".repeat(43)+"\"}"))
            .andExpect(status().isForbidden());
        String body="{\"verifier\":\""+verifier+"\"}";
        mvc.perform(post("/api/client/login-attempts/"+attempt+"/exchange").contentType("application/json").content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.pending").value(true));
        desktopLogins.complete(attempt,memberId);
        var result=mvc.perform(post("/api/client/login-attempts/"+attempt+"/exchange").contentType("application/json").content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.pending").value(false)).andExpect(jsonPath("$.token").isString()).andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("handoff@example.com");
        mvc.perform(post("/api/client/login-attempts/"+attempt+"/exchange").contentType("application/json").content(body))
            .andExpect(status().isGone());
    }

    @Test void unverifiedGoogleIdentityCannotRegisterOrLinkAnExistingEmail() {
        assertThatThrownBy(()->clientAccounts.googleLogin(googleUser("unverified","first@example.com",false)))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(members.count()).isZero();
        members.saveAndFlush(new Member("existing@example.com","기존 회원"));
        assertThatThrownBy(()->clientAccounts.googleLogin(googleUser("new-sub","existing@example.com",true)))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(socials.count()).isZero(); assertThat(members.count()).isEqualTo(1);
    }

    @Test void googleBrowserHandoffRedirectsToGoogleAndMemberCannotEnterAdmin() throws Exception {
        var attempt=desktopLogins.create(ClientAccountService.hash("a".repeat(43)));
        var start=mvc.perform(get("/auth/desktop/start").param("attempt",attempt.toString()))
            .andExpect(redirectedUrl("/oauth2/authorization/google")).andReturn();
        var session=(org.springframework.mock.web.MockHttpSession)start.getRequest().getSession(false);
        mvc.perform(get("/oauth2/authorization/google").session(session)).andExpect(status().is3xxRedirection())
            .andExpect(header().string("Location",org.hamcrest.Matchers.startsWith("https://accounts.google.com/")));
        var memberId=clientAccounts.googleLogin(googleUser("no-admin","member@example.com",true));
        mvc.perform(get("/admin/accounts").header("Authorization","Bearer "+clientAccounts.issueSession(memberId)))
            .andExpect(status().is3xxRedirection());
    }


    private UUID defaultFloor() throws Exception {
        var existing=worldAssets.findByDefaultTileTrue();
        if(existing.isPresent()) return existing.get().getId();
        byte[] bytes;
        try(var input=getClass().getResourceAsStream("/static/admin/tiles/grass-line.png")){bytes=input.readAllBytes();}
        UUID id=worldService.create("maps",Map.of("code","green01","name","green01","active","true","defaultTile","true"));
        worldService.upload("maps",id,Map.of("version","0","frameWidth","64","frameHeight","3","frameCount","1","fps","1"),new MockMultipartFile("file","floor.png","image/png",bytes));
        return id;
    }

    private OidcUser googleUser(String subject,String email,boolean verified){
        var token=new OidcIdToken("test-only-token",Instant.now(),Instant.now().plusSeconds(300),Map.of("iss","https://accounts.google.com","sub",subject,"email",email,"email_verified",verified));
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_MEMBER")),token);
    }

    private UUID friendMember(String suffix) {
        var member=members.saveAndFlush(new Member("friend-"+suffix+"@example.com",suffix));
        farms.saveAndFlush(new Farm(member.getId(),suffix));
        return member.getId();
    }
    private void befriend(UUID a,UUID b) {
        friendService.request(a,friendService.state(b).code()); friendService.respond(b,a,true);
    }
    @Test void pendingFriendRequestsExposeTheOtherFarmsNameAndGrade() throws Exception {
        var a=friendMember("요청자"); var b=friendMember("상대농장주");
        jdbc.update("update gm_farm set name=?,grade=? where member_id=?","초록농장","TREE",b);
        friendService.request(a,friendService.state(b).code());
        mvc.perform(get("/api/client/friends").header("Authorization","Bearer "+clientAccounts.issueSession(a)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.requests[0].farmName").value("초록농장"))
            .andExpect(jsonPath("$.requests[0].grade").value("TREE"))
            .andExpect(jsonPath("$.requests[0].incoming").value(false));
        var incoming=friendService.state(b).requests().getFirst();
        assertThat(incoming.farmName()).isEqualTo("요청자");
        assertThat(incoming.grade()).isEqualTo("SEED");
        withdrawalService.withdraw(b,"회원탈퇴");
        assertThat(friendService.state(a).requests()).isEmpty();
    }
    @Test void friendsRequireAuthenticationAndAcceptOnlyIncomingRequests() throws Exception {
        var a=friendMember("친구가"); var b=friendMember("친구나");
        var token=clientAccounts.issueSession(a);
        mvc.perform(get("/api/client/friends")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/client/friends").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(jsonPath("$.code").isString());
        assertThatThrownBy(()->friendService.request(a,friendService.state(a).code())).hasMessageContaining("다른 친구");
        assertThatThrownBy(()->friendService.visit(a,b)).hasMessageContaining("친구 관계");
        mvc.perform(post("/api/client/friends/requests").header("Authorization","Bearer "+token).contentType("application/json").content("{\"code\":\""+friendService.state(b).code()+"\"}"))
            .andExpect(status().isNoContent());
        assertThat(friendService.state(b).requests().getFirst().incoming()).isTrue();
        assertThatThrownBy(()->friendService.respond(a,b,true)).hasMessageContaining("받은 요청");
        friendService.respond(b,a,true);
        assertThat(friendService.state(a).friends()).hasSize(1);
        assertThat(friendService.state(b).friends()).hasSize(1);
        mvc.perform(post("/api/client/friends/"+b+"/greet").header("Authorization","Bearer "+token)).andExpect(status().isNoContent());
        jdbc.update("update mb_member_session set expires_dtm=? where member_id=?",Instant.now().minusSeconds(1),a);
        mvc.perform(get("/api/client/friends").header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());
        var empty=members.saveAndFlush(new Member("friend-empty@example.com","빈회원"));
        assertThatThrownBy(()->friendService.state(empty.getId())).hasMessageContaining("농장을 먼저");
        withdrawalService.withdraw(empty.getId(),"회원탈퇴");
        assertThat(members.findById(empty.getId())).isEmpty();
    }
    @Test void friendGreetingsAreOncePerDirectionAndSurviveRemoveAndReadd() throws Exception {
        var a=friendMember("인사가"); var b=friendMember("인사나"); befriend(a,b);
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(4)) {
            var jobs=new ArrayList<java.util.concurrent.Future<?>>();
            for(int i=0;i<8;i++) jobs.add(pool.submit(()->friendService.greet(a,b)));
            for(var job:jobs) job.get(15,java.util.concurrent.TimeUnit.SECONDS);
        }
        assertThat(farms.findByMemberId(a).orElseThrow().getPoints()).isEqualTo(10);
        assertThat(farms.findByMemberId(b).orElseThrow().getPoints()).isEqualTo(10);
        friendService.greet(b,a);
        assertThat(farms.findByMemberId(a).orElseThrow().getPoints()).isEqualTo(20);
        assertThat(friendService.news(b).news()).hasSize(1);
        friendService.remove(a,b); befriend(a,b); friendService.greet(a,b);
        assertThat(farms.findByMemberId(a).orElseThrow().getPoints()).isEqualTo(20);
        assertThat(friendService.state(a).friends().getFirst().greeted()).isTrue();
        friendService.read(b,friendService.news(b).serverTime());
        assertThat(friendService.status(b).unread()).isFalse();
    }
    @Test void friendUnavailableTargetDoesNotRevokeTheVisitorsSessionAndResetIsAtKoreanNine() throws Exception {
        var a=friendMember("접속가");var b=friendMember("접속나");befriend(a,b);
        var token=clientAccounts.issueSession(a);
        var state=friendService.state(a);
        assertThat(state.nextResetAt().atZone(java.time.ZoneId.of("Asia/Seoul")).getHour()).isEqualTo(9);
        assertThat(state.nextResetAt()).isAfter(state.serverTime());
        jdbc.update("update mb_member set active=false where member_id=?",b);
        assertThat(friendService.state(a).friends()).hasSize(1);
        assertThat(friendService.state(a).friends().getFirst().available()).isFalse();
        mvc.perform(get("/api/client/friends/"+b+"/farm").header("Authorization","Bearer "+token)).andExpect(status().isNotFound());
        mvc.perform(get("/api/client/me").header("Authorization","Bearer "+token)).andExpect(status().isOk());
        friendService.remove(a,b);
        assertThat(friendService.state(a).friends()).isEmpty();
        jdbc.update("update mb_member set active=true where member_id=?",b);
        befriend(a,b);
        var toy=careItem("toys","friend_boundary_toy",1,0);grantToy(farms.findByMemberId(a).orElseThrow().getId(),toy);
        var gift=UUID.randomUUID();friendService.send(a,b,toy,gift);friendService.collect(b,gift);
        var boundary=Instant.parse("2026-12-10T00:00:00Z"); // Korea 09:00.
        jdbc.update("update gm_friend_gift set collected_dtm=? where friend_gift_id=?",boundary.minusNanos(1000),gift);
        assertThat(friendMapper.giftLoad(b,boundary.minusNanos(1000))).isEqualTo(1);
        assertThat(friendMapper.giftLoad(b,boundary)).isZero();
        jdbc.update("update gm_friend_gift set collected_dtm=? where friend_gift_id=?",boundary,gift);
        assertThat(friendMapper.giftLoad(b,boundary)).isEqualTo(1);
    }
    @Test void friendCapIsThirtyEvenWhenLastTwoRequestsAreAcceptedConcurrently() throws Exception {
        var target=friendMember("정원");
        for(int i=0;i<29;i++) befriend(target,friendMember("정원"+i));
        var a=friendMember("경합가"); var b=friendMember("경합나");
        friendService.request(a,friendService.state(target).code()); friendService.request(b,friendService.state(target).code());
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var jobs=List.of(a,b).stream().map(id->pool.submit(()->{try{friendService.respond(target,id,true);return true;}catch(org.springframework.web.server.ResponseStatusException e){return false;}})).toList();
            int successes=0; for(var job:jobs) if(job.get(20,java.util.concurrent.TimeUnit.SECONDS)) successes++;
            assertThat(successes).isEqualTo(1);
        }
        assertThat(friendService.state(target).friends()).hasSize(30);
        assertThatThrownBy(()->friendService.request(friendMember("초과"),friendService.state(target).code())).hasMessageContaining("30명");
    }
    @Test void friendPetUsesExistingHeartAndOnlyOneAnimalPerFarmWithoutOwnerReward() {
        var f=careFixture(); var visitor=friendMember("돌봄친구"); var second=friendMember("다른돌봄친구");
        befriend(visitor,f.member()); befriend(second,f.member());
        var toy=careItem("toys","friend_pet_toy",9,0); grantToy(f.farm(),toy); care.act(f.member(),f.owned(),"toy",toy);
        care.act(f.member(),f.owned(),"pet",null);
        assertThatThrownBy(()->friendService.pet(visitor,f.member(),f.owned())).hasMessageContaining("하트 말풍선");
        assertThat(friendMapper.done(visitor,f.member(),java.time.LocalDate.now(java.time.ZoneOffset.UTC),"PET")).isFalse();
        jdbc.update("update gm_farm_animal set intimacy=0,last_pet_dtm=null where farm_animal_id=?",f.owned());
        var after=friendService.pet(visitor,f.member(),f.owned());
        assertThat(after.petted()).isTrue(); assertThat(ownedAnimals.findById(f.owned()).orElseThrow().getIntimacy()).isEqualTo(1);
        assertThat(farms.findByMemberId(visitor).orElseThrow().getPoints()).isEqualTo(10);
        assertThat(farms.findByMemberId(f.member()).orElseThrow().getPoints()).isEqualTo(10); // Only the earlier owner pet.
        assertThatThrownBy(()->friendService.pet(visitor,f.member(),f.owned())).hasMessageContaining("이미 쓰다듬");
        assertThatThrownBy(()->friendService.pet(second,f.member(),f.owned())).hasMessageContaining("하트 말풍선");
        jdbc.update("update gm_farm_animal set last_pet_dtm=null,fullness=90 where farm_animal_id=?",f.owned());
        assertThatThrownBy(()->friendService.pet(second,f.member(),f.owned())).hasMessageContaining("하트 말풍선");
        jdbc.update("update gm_farm_animal set fullness=100 where farm_animal_id=?",f.owned());
        friendService.pet(second,f.member(),f.owned());
        assertThat(ownedAnimals.findById(f.owned()).orElseThrow().getIntimacy()).isEqualTo(2);
        friendService.remove(visitor,f.member()); befriend(visitor,f.member());
        assertThatThrownBy(()->friendService.pet(visitor,f.member(),f.owned())).hasMessageContaining("이미 쓰다듬");
        assertThatThrownBy(()->friendService.pet(visitor,f.member(),UUID.randomUUID())).hasMessageContaining("이미 쓰다듬");
    }
    @Test void friendGiftsConsumeImmediatelyAreIdempotentAndExcludeEquippedStock() {
        var f=careFixture(); var recipient=friendMember("선물친구"); var other=friendMember("선물다른친구");
        befriend(f.member(),recipient); befriend(f.member(),other);
        var toy=careItem("toys","friend_gift_toy",3,0); grantToy(f.farm(),toy); care.act(f.member(),f.owned(),"toy",toy);
        assertThat(friendService.toys(f.member())).isEmpty();
        assertThatThrownBy(()->friendService.send(f.member(),recipient,toy,UUID.randomUUID())).hasMessageContaining("사용하지 않는");
        care.act(f.member(),f.owned(),"toy",null); var request=UUID.randomUUID();
        friendService.send(f.member(),recipient,toy,request);
        assertThat(tileInventory.findByFarmIdAndWorldAssetId(f.farm(),toy)).isEmpty();
        friendService.send(f.member(),recipient,toy,request);
        assertThat(friendService.status(recipient).gifts()).hasSize(1);
        assertThatThrownBy(()->friendService.collect(other,request)).hasMessageContaining("선물을 찾을");
        assertThatThrownBy(()->friendService.send(f.member(),recipient,toy,UUID.randomUUID())).hasMessageContaining("오늘 이 친구");
        grantToy(f.farm(),toy); friendService.send(f.member(),other,toy,UUID.randomUUID());
        friendService.collect(recipient,request); friendService.collect(recipient,request);
        assertThat(tileInventory.findByFarmIdAndWorldAssetId(farms.findByMemberId(recipient).orElseThrow().getId(),toy).orElseThrow().getQuantity()).isEqualTo(1);
        assertThat(friendService.status(recipient).gifts()).isEmpty();
    }
    @Test void friendGiftCapIncludesOldPendingAndTodayCollectedAndSerializesConcurrentSenders() throws Exception {
        var recipient=friendMember("수신자"); var toy=careItem("toys","friend_cap_toy",1,0); var senders=new ArrayList<UUID>();
        for(int i=0;i<7;i++){var m=friendMember("발신자"+i);senders.add(m);befriend(m,recipient);grantToy(farms.findByMemberId(m).orElseThrow().getId(),toy);}
        var yesterday=Instant.now().truncatedTo(java.time.temporal.ChronoUnit.DAYS).minusSeconds(1);
        var oldGift=UUID.randomUUID(); friendService.send(senders.getFirst(),recipient,toy,oldGift);
        jdbc.update("update gm_friend_gift set reg_dtm=? where friend_gift_id=?",yesterday,oldGift);
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(4)) {
            var jobs=senders.subList(1,7).stream().map(m->pool.submit(()->{try{friendService.send(m,recipient,toy,UUID.randomUUID());return true;}catch(org.springframework.web.server.ResponseStatusException e){return false;}})).toList();
            int success=0;for(var job:jobs)if(job.get(20,java.util.concurrent.TimeUnit.SECONDS))success++;
            assertThat(success).isEqualTo(4);
        }
        assertThat(friendService.status(recipient).gifts()).hasSize(5);
        friendService.collect(recipient,oldGift);
        assertThat(friendMapper.giftLoad(recipient,Instant.now())).isEqualTo(5);
        assertThat(friendService.status(recipient).gifts()).hasSize(4);
        var blocked=senders.stream().filter(m->!friendMapper.done(m,recipient,java.time.LocalDate.now(java.time.ZoneOffset.UTC),"GIFT")).findFirst().orElseThrow();
        assertThatThrownBy(()->friendService.send(blocked,recipient,toy,UUID.randomUUID())).hasMessageContaining("가득");
        assertThat(friendService.state(blocked).friends().getFirst().giftFull()).isTrue();
        assertThat(tileInventory.findByFarmIdAndWorldAssetId(farms.findByMemberId(blocked).orElseThrow().getId(),toy)).isPresent();
        jdbc.update("update gm_friend_gift set collected_dtm=? where friend_gift_id=?",yesterday,oldGift);
        assertThat(friendMapper.giftLoad(recipient,Instant.now())).isEqualTo(4);
        friendService.send(blocked,recipient,toy,UUID.randomUUID());
        assertThat(friendService.status(recipient).gifts()).hasSize(5);
    }
    @Test void friendTransferAndGreetingRollBackIfNewsCannotBeInserted() {
        var a=friendMember("롤백가"); var b=friendMember("롤백나"); befriend(a,b);
        var toy=careItem("toys","friend_rollback_toy",1,0); var farm=farms.findByMemberId(a).orElseThrow().getId(); grantToy(farm,toy);
        jdbc.execute("alter table mb_friend_news add constraint chk_friend_news_test_guard check(amount<0)");
        try {
            assertThatThrownBy(()->friendService.greet(a,b)).isInstanceOf(Exception.class);
            assertThat(farms.findByMemberId(a).orElseThrow().getPoints()).isZero(); assertThat(farms.findByMemberId(b).orElseThrow().getPoints()).isZero();
            assertThatThrownBy(()->friendService.send(a,b,toy,UUID.randomUUID())).isInstanceOf(Exception.class);
            assertThat(tileInventory.findByFarmIdAndWorldAssetId(farm,toy).orElseThrow().getQuantity()).isEqualTo(1);
            assertThat(friendService.status(b).gifts()).isEmpty();
            assertThat(jdbc.queryForObject("select count(*) from mb_friend_daily",Integer.class)).isZero();
        } finally {jdbc.execute("alter table mb_friend_news drop constraint chk_friend_news_test_guard");}
    }
    @Test void friendNewsUsesCurrentFarmNameAndAnonymizesItAfterWithdrawal() throws Exception {
        var a=friendMember("농장주"); var b=friendMember("소식수신자"); befriend(a,b);
        jdbc.update("update gm_farm set name=? where member_id=?","초록",a);
        friendService.greet(a,b);
        var token=clientAccounts.issueSession(b);
        mvc.perform(get("/api/client/friends/news").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.news[0].farmName").value("초록"));
        friendService.remove(a,b);
        jdbc.update("update gm_farm set name=? where member_id=?","새초록",a);
        assertThat(friendService.news(b).news().getFirst().farmName()).isEqualTo("새초록");
        withdrawalService.withdraw(a,"회원탈퇴");
        var news=friendService.news(b).news().getFirst();
        assertThat(news.actorId()).isNull();
        assertThat(news.farmName()).isNull();
    }
    @Test void friendNewsExpiresAtThirtyDaysButPendingGiftSurvivesAndReadDoesNotHideLaterActivity() {
        var a=friendMember("소식가");var b=friendMember("소식나");befriend(a,b);
        var toy=careItem("toys","friend_old_toy",1,0); grantToy(farms.findByMemberId(a).orElseThrow().getId(),toy);
        var gift=UUID.randomUUID();friendService.send(a,b,toy,gift);
        var old=Instant.now().minusSeconds(31*86400L);
        jdbc.update("update gm_friend_gift set reg_dtm=?",old); jdbc.update("update mb_friend_news set reg_dtm=?",old);
        var through=friendService.news(b).serverTime(); friendService.greet(a,b); friendService.read(b,through);
        assertThat(friendService.status(b).unread()).isTrue();
        friendMapper.cleanup(Instant.now());
        assertThat(friendService.news(b).news()).hasSize(1); assertThat(friendService.status(b).gifts()).hasSize(1);
        friendService.collect(b,gift);assertThat(friendService.status(b).gifts()).isEmpty();
    }
    @Test void friendWithdrawalPreservesOtherPeoplesGiftsAndRollsBackAnonymizationOnFailure() {
        var f=careFixture();var b=friendMember("남을친구");befriend(f.member(),b);
        var toy=careItem("toys","friend_withdraw_toy",1,0);grantToy(f.farm(),toy);
        var gift=UUID.randomUUID();friendService.send(f.member(),b,toy,gift);friendService.greet(f.member(),b);
        jdbc.execute("create table friend_withdraw_guard(farm_id uuid references gm_farm(farm_id))");
        try {
            jdbc.update("insert into friend_withdraw_guard values(?)",f.farm());
            assertThatThrownBy(()->withdrawalService.withdraw(f.member(),"회원탈퇴")).isInstanceOf(Exception.class);
            assertThat(friendMapper.gift(gift).orElseThrow().senderId()).isEqualTo(f.member());
            assertThat(friendService.state(b).friends()).hasSize(1);assertThat(friendService.news(b).news()).allMatch(n->n.actorId().equals(f.member()));
        } finally {jdbc.execute("drop table friend_withdraw_guard");}
        withdrawalService.withdraw(f.member(),"회원탈퇴");
        assertThat(friendMapper.gift(gift).orElseThrow().senderId()).isNull();
        assertThat(friendService.status(b).gifts().getFirst().sender()).isEqualTo("탈퇴한 사용자");
        assertThat(friendService.news(b).news()).allMatch(n->n.actorId()==null);
        assertThat(friendService.state(b).friends()).isEmpty(); assertThat(farms.findByMemberId(b).orElseThrow().getPoints()).isEqualTo(10);
        assertThat(friendMapper.giftLoad(b,Instant.now())).isEqualTo(1);
        var fresh=clientAccounts.googleLogin(googleUser("care-owner","care@example.com",true));clientAccounts.createFarm(fresh,Map.of("name","새농장"));
        assertThat(fresh).isNotEqualTo(f.member());assertThat(friendService.state(fresh).friends()).isEmpty();assertThat(friendService.news(fresh).news()).isEmpty();
        assertThat(friendService.status(fresh).gifts()).isEmpty();
        friendService.collect(b,gift);
        assertThat(tileInventory.findByFarmIdAndWorldAssetId(farms.findByMemberId(b).orElseThrow().getId(),toy)).isPresent();
        withdrawalService.withdraw(b,"회원탈퇴");assertThat(friendMapper.gift(gift)).isEmpty();assertThat(worldAssets.findById(toy)).isPresent();
    }

    private record CareFixture(UUID member,UUID farm,UUID animal,UUID owned,String token) {}
    private CareFixture careFixture() {
        UUID member=clientAccounts.googleLogin(googleUser("care-owner","care@example.com",true));
        clientAccounts.createFarm(member,Map.of("name","돌봄농장"));
        UUID animal=service.create(Map.of("code","care_rabbit","name","토끼","active","true","carePoints","10"));
        var entry=shelter.adopt(member,animal).getFirst();
        return new CareFixture(member,farms.findByMemberId(member).orElseThrow().getId(),animal,entry.ownedAnimalId(),clientAccounts.issueSession(member));
    }
    private UUID careItem(String section,String code,int gain,int price) {
        return worldService.create(section,Map.of("code",code,"name",code,"active","true","price",Integer.toString(price),"grade","희귀","intimacyGain",Integer.toString(gain)));
    }
    @Test void careBubblesCatchUpOnRequestsWithoutScheduledChecks() throws Exception {
        var f=careFixture(); assertThat(care.list(f.member()).getFirst().bubble()).isEqualTo("PET");
        jdbc.update("update gm_farm_animal set state_check_dtm=? where farm_animal_id=?",Instant.now().minusSeconds(10*3600+5),f.owned());
        assertThat(care.list(f.member()).getFirst().fullness()).isEqualTo(50);
        jdbc.update("update gm_farm_animal set state_check_dtm=? where farm_animal_id=?",Instant.now().minusSeconds(3605),f.owned());
        assertThat(care.list(f.member()).getFirst().bubble()).isEqualTo("HUNGER");
        jdbc.update("update gm_farm_animal set fullness=0,state_check_dtm=?,daily_state_check_dtm=? where farm_animal_id=?",Instant.now().minusSeconds(86401),Instant.now().truncatedTo(java.time.temporal.ChronoUnit.DAYS).minusSeconds(1),f.owned());
        var state=care.list(f.member()).getFirst();
        assertThat(state.health()).isEqualTo(80); assertThat(state.bubble()).isEqualTo("HEALTH");
        mvc.perform(get("/api/client/farm/animals").header("Authorization","Bearer "+f.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].health").value(80)).andExpect(jsonPath("$[0].bubble").value("HEALTH"))
            .andExpect(jsonPath("$[0].serverTime").isNotEmpty());
    }
    @Test void directCareActionCatchesUpBeforeValidationWithoutPriorRead() {
        var f=careFixture();
        jdbc.update("update gm_farm_animal set state_check_dtm=? where farm_animal_id=?",Instant.now().minusSeconds(3605),f.owned());
        var fed=care.act(f.member(),f.owned(),"feed",null);
        assertThat(fed.animals().getFirst().fullness()).isEqualTo(100);
        assertThat(fed.points()).isEqualTo("10");
        jdbc.update("update gm_farm_animal set fullness=0,daily_state_check_dtm=? where farm_animal_id=?",Instant.now().truncatedTo(java.time.temporal.ChronoUnit.DAYS).minusSeconds(1),f.owned());
        jdbc.update("update gm_farm set points=100,total_earned_points=100 where farm_id=?",f.farm());
        var healed=care.act(f.member(),f.owned(),"heal",null);
        assertThat(healed.animals().getFirst().health()).isEqualTo(100);
        assertThat(healed.points()).isEqualTo("0");
        assertThat(healed.animals().getFirst().serverTime()).isNotNull();
    }
    @Test void shopSupportsDecorationAndFloorPricesAndAdminUpdates() throws Exception {
        var f=careFixture();
        jdbc.update("update gm_farm set points=100,total_earned_points=100 where farm_id=?",f.farm());
        for(String section:List.of("structures","maps")) {
            UUID id=worldService.create(section,Map.of("code","shop_"+section,"name","상품","active","true"));
            assertThat(worldService.get(section,id).getPrice()).isZero();
            mvc.perform(get("/admin/"+section+"/"+id).with(user(LOGIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"price\"")));
            mvc.perform(post("/admin/"+section+"/"+id).with(user(LOGIN).roles("ADMIN")).with(csrf())
                    .param("version",Long.toString(worldService.get(section,id).getVersion()))
                    .param("name","상품").param("active","true").param("price","25"))
                .andExpect(status().is3xxRedirection());
            assertThat(worldService.get(section,id).getPrice()).isEqualTo(25);
            var request=UUID.randomUUID();
            care.buy(f.member(),id,request);
            care.buy(f.member(),id,request);
            assertThat(tileInventory.findByFarmIdAndWorldAssetId(f.farm(),id).orElseThrow().getQuantity()).isEqualTo(1);
            assertThat(care.shop(f.member()).stream().filter(item->item.id().equals(id)).findFirst().orElseThrow().price()).isEqualTo("25");
            if(section.equals("maps")) {
                assertThatThrownBy(()->care.buy(f.member(),id,UUID.randomUUID()))
                    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
            }
        }
        assertThat(farms.findById(f.farm()).orElseThrow().getPoints()).isEqualTo(50);
    }
    @Test void collectionGroupsAnimalsAndKeepsPastOwnershipWithoutSharingOtherFarms() throws Exception {
        var f=careFixture();
        UUID child=service.createChild(f.animal(),Map.of("code","collection_child","name","하위토끼","active","true","probability","100"));
        String route="/api/client/collection/animals";
        mvc.perform(get(route).header("Authorization","Bearer "+f.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("토끼"))
            .andExpect(jsonPath("$[0].animals[0].id").value(f.animal().toString()))
            .andExpect(jsonPath("$[0].animals[0].discovered").value(true))
            .andExpect(jsonPath("$[0].animals[1].id").value(child.toString()))
            .andExpect(jsonPath("$[0].animals[1].discovered").value(false));
        shelter.adopt(f.member(),f.animal());
        assertThat(jdbc.queryForObject("select count(*) from gm_animal_collection where farm_id=?",Integer.class,f.farm())).isEqualTo(1);
        ownedAnimals.deleteById(f.owned());
        mvc.perform(get(route).header("Authorization","Bearer "+f.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].animals[0].discovered").value(true));
        UUID stranger=clientAccounts.googleLogin(googleUser("collection-other","collection-other@example.com",true));
        clientAccounts.createFarm(stranger,Map.of("name","다른도감"));
        mvc.perform(get(route).header("Authorization","Bearer "+clientAccounts.issueSession(stranger)))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].animals[0].discovered").value(false));
        mvc.perform(get(route)).andExpect(status().isUnauthorized());
    }
    @Test void ownedAnimalCanBeNamedOnlyOnceByItsOwner() throws Exception {
        var f=careFixture();
        String list="/api/client/farm/animals";
        String route=list+"/"+f.owned()+"/name";
        String token="Bearer "+f.token();
        mvc.perform(get(list).header("Authorization",token))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].canName").value(true));

        UUID stranger=clientAccounts.googleLogin(googleUser("name-other","name-other@example.com",true));
        clientAccounts.createFarm(stranger,Map.of("name","다른작명"));
        mvc.perform(post(route).header("Authorization","Bearer "+clientAccounts.issueSession(stranger))
                .contentType("application/json").content("{\"name\":\"다른 이름\"}"))
            .andExpect(status().isNotFound());
        mvc.perform(post(route).header("Authorization",token).contentType("application/json").content("{\"name\":\"  \"}"))
            .andExpect(status().isBadRequest());
        mvc.perform(post(route).header("Authorization",token).contentType("application/json").content("{\"name\":\""+"가".repeat(11)+"\"}"))
            .andExpect(status().isBadRequest());
        mvc.perform(post(route).header("Authorization",token).contentType("application/json").content("{\"name\":\"  토리  \"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.animals[0].name").value("토리"))
            .andExpect(jsonPath("$.animals[0].canName").value(false));
        mvc.perform(post(route).header("Authorization",token).contentType("application/json").content("{\"name\":\"새 이름\"}"))
            .andExpect(status().isConflict());
        mvc.perform(get(list).header("Authorization",token))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("토리"))
            .andExpect(jsonPath("$[0].canName").value(false));
    }
    @Test void builtInFeedingNeedsNoItemAndCommonRewardAndPetCooldownAreEnforced() throws Exception {
        var f=careFixture();
        assertThatThrownBy(()->care.act(f.member(),f.owned(),"feed",null)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(farms.findById(f.farm()).orElseThrow().getPoints()).isZero();
        jdbc.update("update gm_farm_animal set fullness=95 where farm_animal_id=?",f.owned());
        var fed=care.act(f.member(),f.owned(),"feed",null); assertThat(fed.animals().getFirst().fullness()).isEqualTo(100); assertThat(fed.points()).isEqualTo("10");
        var pet=care.act(f.member(),f.owned(),"pet",null); assertThat(pet.points()).isEqualTo("20"); assertThat(pet.animals().getFirst().intimacy()).isEqualTo(1);
        assertThat(care.act(f.member(),f.owned(),"pet",null).points()).isEqualTo("20");
        jdbc.update("update gm_farm_animal set last_pet_dtm=? where farm_animal_id=?",Instant.now().minusSeconds(3601),f.owned());
        assertThat(care.act(f.member(),f.owned(),"pet",null).points()).isEqualTo("30");
        UUID stranger=clientAccounts.googleLogin(googleUser("care-other","care-other@example.com",true)); clientAccounts.createFarm(stranger,Map.of("name","다른돌봄"));
        mvc.perform(post("/api/client/farm/animals/"+f.owned()+"/pet").header("Authorization","Bearer "+clientAccounts.issueSession(stranger)).contentType("application/json").content("{}"))
            .andExpect(status().isNotFound());
    }
    @Test void petRewardsRequireTheVisibleHeartAndHiddenRequestsKeepTheirCooldown() {
        var f=careFixture();
        jdbc.update("update gm_farm_animal set fullness=99 where farm_animal_id=?",f.owned());
        var hungry=care.act(f.member(),f.owned(),"pet",null);
        assertThat(hungry.points()).isEqualTo("0");
        assertThat(hungry.animals().getFirst().intimacy()).isZero();
        assertThat(hungry.animals().getFirst().bubble()).isEqualTo("HUNGER");
        assertThat(hungry.animals().getFirst().nextPetAt()).isNull();
        jdbc.update("update gm_farm_animal set fullness=99,health=99 where farm_animal_id=?",f.owned());
        var sick=care.act(f.member(),f.owned(),"pet",null);
        assertThat(sick.points()).isEqualTo("0");
        assertThat(sick.animals().getFirst().intimacy()).isZero();
        assertThat(sick.animals().getFirst().bubble()).isEqualTo("HEALTH");
        assertThat(sick.animals().getFirst().nextPetAt()).isNull();
        jdbc.update("update gm_farm_animal set health=100,fullness=100 where farm_animal_id=?",f.owned());
        assertThat(care.list(f.member()).getFirst().bubble()).isEqualTo("PET");
        var requested=care.act(f.member(),f.owned(),"pet",null);
        assertThat(requested.points()).isEqualTo("10");
        assertThat(requested.animals().getFirst().intimacy()).isEqualTo(1);
        assertThat(requested.animals().getFirst().bubble()).isNull();
        var repeated=care.act(f.member(),f.owned(),"pet",null);
        assertThat(repeated.points()).isEqualTo("10");
        assertThat(repeated.animals().getFirst().intimacy()).isEqualTo(1);
        assertThat(repeated.animals().getFirst().nextPetAt()).isCloseTo(requested.animals().getFirst().nextPetAt(),within(1,java.time.temporal.ChronoUnit.MICROS));
    }
    @Test void feedingAtNinetyNineFullnessImmediatelyRevealsTheReadyHeart() {
        var f=careFixture();
        jdbc.update("update gm_farm_animal set fullness=99 where farm_animal_id=?",f.owned());
        assertThat(care.list(f.member()).getFirst().bubble()).isEqualTo("HUNGER");
        var fed=care.act(f.member(),f.owned(),"feed",null).animals().getFirst();
        assertThat(fed.fullness()).isEqualTo(100);
        assertThat(fed.bubble()).isEqualTo("PET");
    }
    @Test void careExperienceIsIndependentOfPointsAndFullIntimacyStillEarnsHourlyExperience() throws Exception {
        var f=careFixture();
        jdbc.update("update gm_animal set care_points=0 where animal_id=?",f.animal());
        jdbc.update("update gm_farm_animal set fullness=95 where farm_animal_id=?",f.owned());
        care.act(f.member(),f.owned(),"feed",null);
        assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isEqualTo(100);
        assertThatThrownBy(()->care.act(f.member(),f.owned(),"feed",null)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        jdbc.update("update gm_farm_animal set intimacy=100 where farm_animal_id=?",f.owned());
        var first=care.act(f.member(),f.owned(),"pet",null);
        assertThat(first.points()).isEqualTo("0");
        assertThat(first.animals().getFirst().intimacy()).isEqualTo(100);
        assertThat(first.animals().getFirst().bubble()).isNull();
        var farm=farms.findById(f.farm()).orElseThrow();
        assertThat(farm.getExperiencePoints()).isEqualTo(200);
        assertThat(farm.getGrade()).isEqualTo(FarmGrade.SEED);
        care.act(f.member(),f.owned(),"pet",null);
        assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isEqualTo(200);
        jdbc.update("update gm_farm_animal set last_pet_dtm=? where farm_animal_id=?",Instant.now().minusSeconds(3601),f.owned());
        care.act(f.member(),f.owned(),"pet",null);
        assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isEqualTo(300);
        jdbc.update("update gm_farm_animal set health=90,last_pet_dtm=null where farm_animal_id=?",f.owned());
        care.act(f.member(),f.owned(),"pet",null);
        assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isEqualTo(300);
        jdbc.update("update gm_farm set points=1000000,total_earned_points=1000000 where farm_id=?",f.farm());
        mvc.perform(get("/api/client/me/overview").header("Authorization","Bearer "+f.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.experiencePoints").value("300"))
            .andExpect(jsonPath("$.remainingExperience").value("700"))
            .andExpect(jsonPath("$.nextGradeExperience").value("1000"))
            .andExpect(jsonPath("$.gradeProgress").value(30));
        UUID other=clientAccounts.googleLogin(googleUser("experience-other","experience-other@example.com",true));
        clientAccounts.createFarm(other,Map.of("name","경험치격리"));
        assertThatThrownBy(()->care.act(other,f.owned(),"feed",null)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(farms.findByMemberId(other).orElseThrow().getExperiencePoints()).isZero();
        assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isEqualTo(300);
    }
    @Test void careExperienceAndStateRollBackTogetherOnOverflow() {
        var f=careFixture();
        jdbc.update("update gm_farm set experience_points=? where farm_id=?",Long.MAX_VALUE,f.farm());
        jdbc.update("update gm_farm_animal set fullness=95 where farm_animal_id=?",f.owned());
        assertThatThrownBy(()->care.act(f.member(),f.owned(),"feed",null)).isInstanceOf(ArithmeticException.class);
        assertThat(farms.findById(f.farm()).orElseThrow().getPoints()).isZero();
        assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isEqualTo(Long.MAX_VALUE);
        assertThat(ownedAnimals.findById(f.owned()).orElseThrow().getFullness()).isEqualTo(95);
    }
    @Test void hospitalChargesOnlyForSuccessfulTreatmentAndDoesNotReduceEarnedPoints() {
        var f=careFixture();
        assertThatThrownBy(()->care.act(f.member(),f.owned(),"heal",null)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        jdbc.update("update gm_farm_animal set health=50 where farm_animal_id=?",f.owned());
        assertThatThrownBy(()->care.act(f.member(),f.owned(),"heal",null)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        jdbc.update("update gm_farm set points=150,total_earned_points=150 where farm_id=?",f.farm());
        assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isZero();
        var healed=care.act(f.member(),f.owned(),"heal",null); assertThat(healed.points()).isEqualTo("50"); assertThat(healed.animals().getFirst().health()).isEqualTo(100);
        assertThat(farms.findById(f.farm()).orElseThrow().getTotalEarnedPoints()).isEqualTo(150);
        assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isEqualTo(100);
        assertThatThrownBy(()->care.act(f.member(),f.owned(),"heal",null)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isEqualTo(100);
    }
    private com.tinydays.backend.service.farm.FarmGiftService.State readyGift(CareFixture f) {
        jdbc.update("insert into gm_farm_gift(farm_id,cycle_date,collected_count) values(?,?,0)",
                f.farm(), java.time.LocalDate.now(java.time.ZoneOffset.UTC));
        return gifts.visit(f.member());
    }
    @Test void giftsAreHourlyLimitedIdempotentAndDoNotGrantExperience() throws Exception {
        var f=careFixture();
        mvc.perform(post("/api/client/farm/gifts/visit")).andExpect(status().isUnauthorized());
        var gift=readyGift(f);
        assertThat(gift.giftId()).isNotNull();
        assertThat(gifts.visit(f.member()).giftId()).isEqualTo(gift.giftId());
        UUID stranger=clientAccounts.googleLogin(googleUser("gift-other","gift-other@example.com",true));
        assertThatThrownBy(()->gifts.visit(stranger)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        clientAccounts.createFarm(stranger,Map.of("name","선물다른농장"));
        assertThat(gifts.visit(stranger).giftId()).isEqualTo(gift.giftId());
        jdbc.update("update gm_farm_gift set collected_count=4 where farm_id=?",f.farm());
        mvc.perform(post("/api/client/farm/gifts/"+gift.giftId()+"/collect").header("Authorization","Bearer "+f.token()))
            .andExpect(status().isGone());
        assertThat(gifts.collect(f.member(),gift.giftId()).collected()).isTrue();
        assertThat(gifts.collect(f.member(),gift.giftId()).collected()).isFalse();
        assertThat(gifts.visit(f.member()).giftId()).isNull();
        var farm=farms.findById(f.farm()).orElseThrow();
        assertThat(farm.getPoints()).isEqualTo(50);
        assertThat(farm.getTotalEarnedPoints()).isEqualTo(50);
        assertThat(farm.getExperiencePoints()).isZero();
        assertThat(farms.findByMemberId(stranger).orElseThrow().getPoints()).isZero();
        assertThat(gifts.collect(stranger,gift.giftId()).collected()).isTrue();
        assertThat(farms.findById(f.farm()).orElseThrow().getPoints()).isEqualTo(50);
        assertThatThrownBy(()->gifts.collect(f.member(),UUID.randomUUID())).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
    @Test void giftCollectionRollsBackPointsAndPickupRecordTogether() {
        var f=careFixture(); var gift=readyGift(f);
        jdbc.execute("alter table gm_farm_gift add constraint gift_test_guard check (collected_count=0)");
        try {
            assertThatThrownBy(()->gifts.collect(f.member(),gift.giftId())).isInstanceOf(Exception.class);
            assertThat(farms.findById(f.farm()).orElseThrow().getPoints()).isZero();
            assertThat(gifts.visit(f.member()).giftId()).isEqualTo(gift.giftId());
        } finally { jdbc.execute("alter table gm_farm_gift drop constraint gift_test_guard"); }
        assertThat(gifts.collect(f.member(),gift.giftId()).points()).isEqualTo("50");
    }
    @Test void paidPurchasesAreIdempotentAndInsufficientFundsDoNotCreateStock() throws Exception {
        var f=careFixture(); UUID toy=careItem("structures","paid_decoration",1,30),request=UUID.randomUUID();
        jdbc.update("update gm_farm set points=50,total_earned_points=50 where farm_id=?",f.farm());
        String body="{\"itemId\":\""+toy+"\",\"requestId\":\""+request+"\"}";
        for(int i=0;i<2;i++) mvc.perform(post("/api/client/farm/animals/shop/buy").header("Authorization","Bearer "+f.token()).contentType("application/json").content(body)).andExpect(status().isOk());
        assertThat(farms.findById(f.farm()).orElseThrow().getPoints()).isEqualTo(20);
        assertThat(tileInventory.findByFarmIdAndWorldAssetId(f.farm(),toy).orElseThrow().getQuantity()).isEqualTo(1);
        mvc.perform(post("/api/client/farm/animals/shop/buy").header("Authorization","Bearer "+f.token()).contentType("application/json").content(body.replace(request.toString(),UUID.randomUUID().toString())))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("포인트가 부족해요."));
        assertThat(jdbc.queryForObject("select count(*) from gm_item_purchase",Integer.class)).isEqualTo(1);
        assertThat(farms.findById(f.farm()).orElseThrow().getPoints()).isEqualTo(20);
    }
    @Test void toysRespectInventoryCapacityAndCapIntimacyWithoutRepeatedRewards() {
        var f=careFixture(); UUID toy=careItem("toys","care_ball",5,0); grantToy(f.farm(),toy);
        var second=ownedAnimals.saveAndFlush(new FarmAnimal(f.farm(),createAnimal("care_other")));
        care.act(f.member(),f.owned(),"toy",toy);
        assertThatThrownBy(()->care.act(f.member(),second.getId(),"toy",toy)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        jdbc.update("update gm_farm_animal set intimacy=98 where farm_animal_id=?",f.owned());
        var result=care.act(f.member(),f.owned(),"pet",null); assertThat(result.animals().stream().filter(a->a.ownedAnimalId().equals(f.owned())).findFirst().orElseThrow().intimacy()).isEqualTo(100);
        assertThat(result.points()).isEqualTo("10");
        assertThat(care.act(f.member(),f.owned(),"pet",null).points()).isEqualTo("10");
        jdbc.update("update gm_farm_animal set last_pet_dtm=? where farm_animal_id=?",Instant.now().minusSeconds(3601),f.owned());
        var fullReward=care.act(f.member(),f.owned(),"pet",null);
        assertThat(fullReward.points()).isEqualTo("20");
        assertThat(fullReward.animals().stream().filter(a->a.ownedAnimalId().equals(f.owned())).findFirst().orElseThrow().intimacy()).isEqualTo(100);
        assertThat(care.act(f.member(),f.owned(),"pet",null).points()).isEqualTo("20");
        var rewardedFarm=farms.findById(f.farm()).orElseThrow();
        assertThat(rewardedFarm.getTotalEarnedPoints()).isEqualTo(20);
        assertThat(rewardedFarm.getExperiencePoints()).isEqualTo(200);
        care.act(f.member(),f.owned(),"toy",null); care.act(f.member(),second.getId(),"toy",toy);
    }
    @Test void growthRequiresReadyAssetsAndFullStatsThenPersistsResultAndInheritsRewards() {
        var f=careFixture();
        UUID child=service.createChild(f.animal(),Map.of("code","pink_rabbit","name","분홍토끼","active","true","probability","100"));
        jdbc.update("update gm_farm_animal set intimacy=100 where farm_animal_id=?",f.owned());
        assertThat(care.list(f.member()).getFirst().canGrow()).isFalse();
        var asset=new AnimalAsset(child,1,AnimalAction.IDLE); asset.replace("pink.png",16,16,16,16,1,1,100); assets.saveAndFlush(asset);
        UUID unfinished=service.createChild(f.animal(),Map.of("code","unfinished","name","미완성","active","true","probability","50"));
        assertThat(care.list(f.member()).getFirst().canGrow()).isFalse();
        jdbc.update("update gm_animal set active=false where animal_id=?",unfinished);
        assertThat(care.list(f.member()).getFirst().evolved()).isFalse();
        assertThat(care.list(f.member()).getFirst().canGrow()).isTrue();
        assertThat(care.list(f.member()).getFirst().bubble()).isEqualTo("PET");
        assertThat(care.act(f.member(),f.owned(),"pet",null).animals().getFirst().bubble()).isEqualTo("GROW");
        assertThat(farms.findById(f.farm()).orElseThrow().getPoints()).isEqualTo(10);
        jdbc.update("update gm_farm_animal set state_check_dtm=? where farm_animal_id=?",Instant.now().minusSeconds(3601),f.owned());
        assertThatThrownBy(()->care.act(f.member(),f.owned(),"grow",null)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        jdbc.update("update gm_farm_animal set state_check_dtm=?,fullness=100 where farm_animal_id=?",Instant.now(),f.owned());
        var result=care.act(f.member(),f.owned(),"grow",null).animals().getFirst(); assertThat(result.id()).isEqualTo(child); assertThat(result.ownedAnimalId()).isEqualTo(f.owned());
        assertThat(result.carePoints()).isEqualTo(10); assertThat(result.canGrow()).isFalse();
        assertThat(result.evolved()).isTrue();
        assertThat(result.intimacy()).isZero();
        assertThat(result.fullness()).isEqualTo(100); assertThat(result.health()).isEqualTo(100);
        assertThat(ownedAnimals.findById(f.owned()).orElseThrow().getIntimacy()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from gm_animal_evolution",Integer.class)).isEqualTo(1);
        assertThatThrownBy(()->care.act(f.member(),f.owned(),"grow",null)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(shelter.list(f.member())).hasSize(1); assertThat(shelter.list(f.member()).getFirst().owned()).isTrue();
        jdbc.update("update gm_shelter_adoption set visit_date=? where farm_id=?",
            java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusDays(1),f.farm());
        shelter.adopt(f.member(),f.animal()); assertThat(care.list(f.member())).hasSize(2);
        jdbc.update("update gm_farm_animal set fullness=95 where farm_animal_id=?",f.owned());
        jdbc.update("update gm_animal set care_points=25 where animal_id=?",f.animal());
        assertThat(care.act(f.member(),f.owned(),"feed",null).points()).isEqualTo("35");
        UUID second=ownedAnimals.findByFarmId(f.farm()).stream().filter(a->a.getAnimalId().equals(f.animal())).findFirst().orElseThrow().getId();
        jdbc.update("update gm_farm_animal set intimacy=100 where farm_animal_id=?",second);
        care.act(f.member(),second,"grow",null);
        assertThat(care.list(f.member())).hasSize(2).allMatch(a->a.id().equals(child));
        assertThat(jdbc.queryForList("select animal_id from gm_animal_collection where farm_id=?",UUID.class,f.farm()))
            .containsExactlyInAnyOrder(f.animal(),child);
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"17","100"})
    void growthAcceptsSixEqualCandidatesAboveOneHundred(String probability) {
        var f=careFixture();
        var children=new java.util.ArrayList<UUID>();
        for(int i=0;i<6;i++) {
            UUID child=service.createChild(f.animal(),Map.of("code","equal_child_"+i,"name","성장 동물","active","true","probability",probability));
            var asset=new AnimalAsset(child,1,AnimalAction.IDLE);
            asset.replace("child_"+i+".png",16,16,16,16,1,1,100); assets.saveAndFlush(asset);
            children.add(child);
        }
        jdbc.update("update gm_farm_animal set intimacy=100 where farm_animal_id=?",f.owned());
        assertThat(service.growthReady(f.animal())).isTrue();
        assertThat(care.list(f.member()).getFirst().canGrow()).isTrue();
        assertThat(care.act(f.member(),f.owned(),"grow",null).animals().getFirst().id()).isIn(children);
    }
    @Test void careAdministrationRendersSettingsAndValidatesChildProbabilities() throws Exception {
        var f=careFixture();
        for(String section:List.of("toys")) {
            UUID id=careItem(section,"admin_"+section,3,10);
            mvc.perform(get("/admin/"+section).with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk());
            mvc.perform(get("/admin/"+section+"/new").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk());
            mvc.perform(get("/admin/"+section+"/"+id).with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk()).andExpect(content().string(containsString("쓰다듬기 친밀도 증가량")));
        }
        mvc.perform(post("/admin/animals/"+f.animal()+"/children").with(user(LOGIN).roles("ADMIN")).with(csrf()).param("code","admin_child").param("name","분홍토끼").param("active","true").param("probability","33.33"))
            .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        UUID child=service.children(f.animal()).getFirst().getId();
        assertThat(service.children(f.animal()).getFirst().getEvolutionWeight()).isEqualTo(3333);
        mvc.perform(get("/admin/animals/"+f.animal()).with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk()).andExpect(content().string(containsString("성장 대기")));
        mvc.perform(get("/admin/animals/"+child).with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk()).andExpect(content().string(containsString("성장 확률")));
        assertThatThrownBy(()->service.createChild(child,Map.of("code","grandchild","name","bad"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->service.createChild(f.animal(),Map.of("code","bad_child","name","bad","probability","33.333"))).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void concurrentPetAndFeedRequestsCannotDuplicateRewards() throws Exception {
        var f=careFixture();
        jdbc.update("update gm_farm_animal set fullness=50 where farm_animal_id=?",f.owned());
        var pool=java.util.concurrent.Executors.newFixedThreadPool(4);
        try {
            var tasks=new ArrayList<java.util.concurrent.Future<?>>();
            for(int i=0;i<4;i++) { String action=i<2?"feed":"pet"; tasks.add(pool.submit(()->{try { care.act(f.member(),f.owned(),action,null); } catch(org.springframework.web.server.ResponseStatusException expected) {} })); }
            for(var task:tasks) task.get(15,java.util.concurrent.TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); }
        assertThat(farms.findById(f.farm()).orElseThrow().getPoints()).isEqualTo(20);
    }

    @Test void builtInFeedRouteRequiresOwnershipAndRejectsFullAnimals() throws Exception {
        var f=careFixture();
        String route="/api/client/farm/animals/"+f.owned()+"/feed";
        mvc.perform(post(route).header("Authorization","Bearer "+f.token()).contentType("application/json").content("{}"))
            .andExpect(status().isConflict());
        jdbc.update("update gm_farm_animal set fullness=95 where farm_animal_id=?",f.owned());
        UUID stranger=clientAccounts.googleLogin(googleUser("feed-stranger","feed-stranger@example.com",true));
        clientAccounts.createFarm(stranger,Map.of("name","다른밥농장"));
        mvc.perform(post(route).header("Authorization","Bearer "+clientAccounts.issueSession(stranger)).contentType("application/json").content("{}"))
            .andExpect(status().isNotFound());
        mvc.perform(post(route).header("Authorization","Bearer "+f.token()).contentType("application/json").content("{}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.animals[0].fullness").value(100)).andExpect(jsonPath("$.points").value("10"));
        mvc.perform(post(route).header("Authorization","Bearer "+f.token()).contentType("application/json").content("{}"))
            .andExpect(status().isConflict());
        assertThat(tileInventory.findAllByFarmId(f.farm())).isEmpty();
        mvc.perform(get("/admin/foods").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isNotFound());
    }

    @Test void animalCapacityBlocksNewAdoptionsButKeepsExistingAnimalsAndAllowsGradeUpAndRelease() {
        var f=careFixture();
        ownedAnimals.saveAndFlush(new FarmAnimal(f.farm(),f.animal()));
        ownedAnimals.saveAndFlush(new FarmAnimal(f.farm(),f.animal()));
        assertThat(clientAccounts.profile(f.member()).get("animalCapacity")).isEqualTo(3);
        // Retrying an already completed adoption must remain idempotent, even at capacity.
        assertThat(shelter.adopt(f.member(),f.animal())).hasSize(3);
        jdbc.update("delete from gm_shelter_adoption where farm_id=?",f.farm());
        assertThatThrownBy(()->shelter.adopt(f.member(),f.animal()))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class).hasMessageContaining("3마리");
        assertThat(ownedAnimals.findByFarmId(f.farm())).hasSize(3);
        jdbc.update("update gm_farm set grade='SPROUT' where farm_id=?",f.farm());
        assertThat(clientAccounts.profile(f.member()).get("animalCapacity")).isEqualTo(6);
        assertThat(shelter.adopt(f.member(),f.animal())).hasSize(4);
        jdbc.update("update gm_farm set grade='SEED' where farm_id=?",f.farm());
        jdbc.update("delete from gm_shelter_adoption where farm_id=?",f.farm());
        assertThatThrownBy(()->shelter.adopt(f.member(),f.animal())).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(ownedAnimals.findByFarmId(f.farm())).hasSize(4);
        var entries=ownedAnimals.findByFarmId(f.farm());
        intakeService.release(f.member(),entries.get(0).getId(),"새 가족을 찾아주세요");
        intakeService.release(f.member(),entries.get(1).getId(),"새 가족을 찾아주세요");
        assertThat(shelter.adopt(f.member(),f.animal())).hasSize(3);
    }

    @Autowired com.tinydays.backend.service.animal.WalkPlaceService walkPlaces;
    @Autowired com.tinydays.backend.mapper.animal.AnimalWalkMapper walkMapper;

    private UUID walkPlace(UUID toy, int chance) {
        return walkPlaces.save(null,Map.of("name","꽃길","description","작은 꽃이 피어 있는 산책길이에요.","active","true","dropChance",Integer.toString(chance),"weight_"+toy,"1"));
    }
    private void returnWalk(UUID owned, UUID request) {
        var end=Instant.now().minusSeconds(1);
        jdbc.update("update gm_farm_animal set walk_end_dtm=? where farm_animal_id=?",java.sql.Timestamp.from(end),owned);
        jdbc.update("update gm_animal_walk set reg_dtm=?,return_dtm=? where walk_id=?",java.sql.Timestamp.from(end.minusSeconds(3600)),java.sql.Timestamp.from(end),request);
    }
    @Test void walkStartIsAuthenticatedScopedIdempotentAndBlocksCareWhileAway() throws Exception {
        var f=careFixture(); var toy=careItem("toys","walk_toy",3,0); var place=walkPlace(toy,100); var request=UUID.randomUUID();
        mvc.perform(get("/api/client/farm/walks")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/client/farm/walks").header("Authorization","Bearer "+f.token()).contentType("application/json").content("{}"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/client/farm/walks").header("Authorization","Bearer "+f.token()).contentType("application/json")
                .content("{\"id\":\""+f.owned()+"\",\"placeId\":\""+place+"\",\"requestId\":\""+request+"\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.animals[0].walkEndsAt").exists()).andExpect(jsonPath("$.results.length()").value(0));
        var state=care.walks(f.member());
        assertThat(state.animals().getFirst().walkEndsAt()).isAfter(Instant.now().plusSeconds(3590));
        assertThat(state.results()).isEmpty();
        assertThat(care.startWalk(f.member(),f.owned(),place,request).animals()).hasSize(1);
        assertThat(jdbc.queryForObject("select count(*) from gm_animal_walk",Integer.class)).isEqualTo(1);
        assertThatThrownBy(()->care.startWalk(f.member(),f.owned(),place,UUID.randomUUID())).hasMessageContaining("산책 중");
        for (String action:List.of("feed","pet","heal","toy","grow"))
            assertThatThrownBy(()->care.act(f.member(),f.owned(),action,null)).hasMessageContaining("돌아온 뒤");
        assertThatThrownBy(()->care.nameAnimal(f.member(),f.owned(),"산책친구")).hasMessageContaining("돌아온 뒤");
        assertThatThrownBy(()->intakeService.release(f.member(),f.owned(),"사유")).hasMessageContaining("돌아온 뒤");
        UUID other=clientAccounts.googleLogin(googleUser("walk-other","walk-other@example.com",true));
        assertThat(care.walks(other).animals()).isEmpty();
        clientAccounts.createFarm(other,Map.of("name","다른농장"));
        assertThatThrownBy(()->care.startWalk(other,f.owned(),place,request)).hasMessageContaining("이미 사용된");
        assertThatThrownBy(()->care.startWalk(other,f.owned(),place,UUID.randomUUID())).hasMessageContaining("찾을 수 없어요");
        assertThat(care.walks(other).results()).isEmpty();
        jdbc.update("update mb_member_session set expires_dtm=? where member_id=?",Instant.now().minusSeconds(1),f.member());
        mvc.perform(get("/api/client/farm/walks").header("Authorization","Bearer "+f.token())).andExpect(status().isUnauthorized());
    }
    @Test void earlyWalkReturnIsScopedIdempotentAndGrantsNothing() throws Exception {
        var f=careFixture(); var toy=careItem("toys","early_return",3,0); var place=walkPlace(toy,100); var request=UUID.randomUUID();
        var end=care.startWalk(f.member(),f.owned(),place,request).animals().getFirst().walkEndsAt();
        var body="{\"id\":\""+f.owned()+"\",\"endsAt\":\""+end+"\"}";
        mvc.perform(post("/api/client/farm/walks/return").contentType("application/json").content(body)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/client/farm/walks/return").header("Authorization","Bearer "+f.token()).contentType("application/json").content("{}"))
            .andExpect(status().isBadRequest());
        var other=clientAccounts.googleLogin(googleUser("early-other","early-other@example.com",true));
        clientAccounts.createFarm(other,Map.of("name","이웃농장"));
        assertThatThrownBy(()->care.returnWalk(other,f.owned(),end)).hasMessageContaining("찾을 수 없어요");
        mvc.perform(post("/api/client/farm/walks/return").header("Authorization","Bearer "+f.token()).contentType("application/json").content(body))
            .andExpect(status().isOk());
        var animal=care.returnWalk(f.member(),f.owned(),end).animals().getFirst();
        assertThat(animal.walkEndsAt()).isNull();
        assertThat(animal.fullness()).isEqualTo(100); assertThat(animal.intimacy()).isZero();
        assertThat(walkMapper.request(request).orElseThrow().completed()).isTrue();
        assertThat(walkMapper.request(request).orElseThrow().rewardItemId()).isNull();
        assertThat(walkMapper.request(request).orElseThrow().experienceReward()).isZero();
        assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isZero();
        assertThat(tileInventory.findByFarmIdAndWorldAssetId(f.farm(),toy)).isEmpty();
        var next=care.startWalk(f.member(),f.owned(),place,UUID.randomUUID()).animals().getFirst().walkEndsAt();
        assertThat(care.returnWalk(f.member(),f.owned(),end).animals().getFirst().walkEndsAt().toEpochMilli()).isEqualTo(next.toEpochMilli());
        jdbc.update("update mb_member_session set expires_dtm=? where member_id=?",Instant.now().minusSeconds(1),f.member());
        mvc.perform(post("/api/client/farm/walks/return").header("Authorization","Bearer "+f.token()).contentType("application/json").content(body)).andExpect(status().isUnauthorized());
    }
    @Test void failedEarlyWalkReturnRollsBackAndCompletedWalksKeepTheirNormalReward() {
        var f=careFixture(); var toy=careItem("toys","early_rollback",3,0); var place=walkPlace(toy,100); var request=UUID.randomUUID();
        var end=care.startWalk(f.member(),f.owned(),place,request).animals().getFirst().walkEndsAt();
        jdbc.execute("alter table gm_farm_animal add constraint early_return_guard check(walk_end_dtm is not null)");
        try {
            assertThatThrownBy(()->care.returnWalk(f.member(),f.owned(),end)).isInstanceOf(Exception.class);
            assertThat(ownedAnimals.findById(f.owned()).orElseThrow().getWalkEndsAt()).isNotNull();
            assertThat(walkMapper.request(request).orElseThrow().completed()).isFalse();
            assertThat(walkMapper.request(request).orElseThrow().rewardItemId()).isEqualTo(toy);
        } finally { jdbc.execute("alter table gm_farm_animal drop constraint early_return_guard"); }
        returnWalk(f.owned(),request);
        var animal=care.returnWalk(f.member(),f.owned(),end).animals().getFirst();
        assertThat(animal.walkEndsAt()).isNull(); assertThat(animal.intimacy()).isEqualTo(5);
        care.returnWalk(f.member(),f.owned(),end);
        assertThat(tileInventory.findByFarmIdAndWorldAssetId(f.farm(),toy).orElseThrow().getQuantity()).isEqualTo(1);
    }
    @Test void withdrawalDeletesEarlyReturnHistory() {
        var f=careFixture(); var toy=careItem("toys","early_withdraw",3,0); var place=walkPlace(toy,100); var request=UUID.randomUUID();
        var end=care.startWalk(f.member(),f.owned(),place,request).animals().getFirst().walkEndsAt();
        care.returnWalk(f.member(),f.owned(),end);
        withdrawalService.withdraw(f.member(),"회원탈퇴");
        assertThat(walkMapper.request(request)).isEmpty();
        assertThat(ownedAnimals.findById(f.owned())).isEmpty();
        assertThat(walkMapper.place(place).active()).isTrue();
    }
    private MockMultipartFile walkThumbnail() throws Exception {
        var image=new java.awt.image.BufferedImage(640,360,java.awt.image.BufferedImage.TYPE_INT_ARGB);
        var bytes=new java.io.ByteArrayOutputStream(); javax.imageio.ImageIO.write(image,"png",bytes);
        return new MockMultipartFile("file","walk.png","image/png",bytes.toByteArray());
    }
    @Test void walkThumbnailsValidateUploadReplaceRollbackAndRemainSharedOnWithdrawal() throws Exception {
        var f=careFixture(); var toy=careItem("toys","walk_thumbnail",3,0); var place=walkPlace(toy,0);
        mvc.perform(multipart("/admin/walks/"+place+"/thumbnail").file(walkThumbnail()).with(user(LOGIN).roles("ADMIN")).param("version","0"))
            .andExpect(status().isForbidden());
        mvc.perform(multipart("/admin/walks/"+place+"/thumbnail").file(png()).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("version","0"))
            .andExpect(flash().attribute("error",containsString("640 × 360px")));
        assertThat(walkMapper.place(place).hasThumbnail()).isFalse();
        mvc.perform(get("/admin/walks/"+place).with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("640 × 360px")));
        mvc.perform(multipart("/admin/walks/"+place+"/thumbnail").file(walkThumbnail()).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("version","0"))
            .andExpect(status().is3xxRedirection()).andExpect(flash().attribute("message","썸네일을 저장했습니다."));
        String original=walkMapper.thumbnailKey(place);
        assertThat(original).startsWith("walks/"+place+"/");
        assertThat(walkMapper.place(place).hasThumbnail()).isTrue();
        when(storage.read(original)).thenReturn(walkThumbnail().getBytes());
        mvc.perform(get("/api/client/farm/walks/places/"+place+"/thumbnail")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/client/farm/walks/places/"+place+"/thumbnail").header("Authorization","Bearer "+f.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.image").value(org.hamcrest.Matchers.startsWith("data:image/png;base64,")));
        mvc.perform(get("/admin/walks/"+place+"/thumbnail").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        assertThatThrownBy(()->walkPlaces.thumbnail(place,0,walkThumbnail())).hasMessageContaining("다른 창");
        doThrow(new StorageException()).when(storage).upload(anyString(),any(byte[].class));
        assertThatThrownBy(()->walkPlaces.thumbnail(place,1,walkThumbnail())).isInstanceOf(StorageException.class);
        assertThat(walkMapper.thumbnailKey(place)).isEqualTo(original);
        assertThat(walkMapper.place(place).version()).isEqualTo(1);
        verify(storage,never()).delete(original);
        doNothing().when(storage).upload(anyString(),any(byte[].class));
        walkPlaces.thumbnail(place,1,walkThumbnail());
        verify(storage).delete(original);
        String replacement=walkMapper.thumbnailKey(place);
        withdrawalService.withdraw(f.member(),"회원탈퇴");
        assertThat(walkMapper.thumbnailKey(place)).isEqualTo(replacement);
        verify(storage,never()).delete(replacement);
        walkPlaces.removeThumbnail(place,2);
        verify(storage).delete(replacement);
        assertThat(walkMapper.place(place).hasThumbnail()).isFalse();
    }
    @Test void walkExperienceIsAdminConfiguredFrozenAtDepartureAndCanBeZero() throws Exception {
        var f=careFixture(); var toy=careItem("toys","walk_exp",3,0); var place=walkPlace(toy,0);
        assertThat(walkMapper.place(place).experienceReward()).isEqualTo(100);
        mvc.perform(get("/admin/walks/new").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"experienceReward\"")));
        for(var invalid:List.of("-1","1000001","1.5","")) {
            mvc.perform(post("/admin/walks/"+place).with(user(LOGIN).roles("ADMIN")).with(csrf())
                .param("name","꽃길").param("dropChance","0").param("version","0").param("experienceReward",invalid))
                .andExpect(status().isOk()).andExpect(content().string(containsString("0~1000000 사이 정수")));
        }
        mvc.perform(post("/admin/walks/"+place).with(user(LOGIN).roles("ADMIN")).with(csrf())
            .param("name","꽃길").param("active","true").param("dropChance","0").param("version","0").param("experienceReward","1500"))
            .andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/walks/"+place).with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("value=\"1500\"")));
        mvc.perform(get("/admin/walks").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("1500 EXP")));
        mvc.perform(get("/api/client/farm/walks").header("Authorization","Bearer "+f.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.places[0].experienceReward").value(1500));
        var request=UUID.randomUUID(); care.startWalk(f.member(),f.owned(),place,request);
        assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isZero();
        walkPlaces.save(place,Map.of("name","꽃길","active","true","dropChance","0","version","1","experienceReward","0"));
        assertThat(walkMapper.request(request).orElseThrow().experienceReward()).isEqualTo(1500);
        returnWalk(f.owned(),request); care.walks(f.member()); care.walks(f.member());
        var farm=farms.findById(f.farm()).orElseThrow();
        assertThat(farm.getExperiencePoints()).isEqualTo(1500); assertThat(farm.getGrade()).isEqualTo(FarmGrade.SPROUT);
        var next=UUID.randomUUID(); care.startWalk(f.member(),f.owned(),place,next); returnWalk(f.owned(),next); care.walks(f.member());
        assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isEqualTo(1500);
    }
    @Test void walksUseOnlyTheChosenPlacesToysAndSettleStatsAndRewardOnce() {
        var f=careFixture(); var toy=careItem("toys","walk_reward",3,0); var excluded=careItem("toys","walk_excluded",3,0);
        var place=walkPlace(toy,100); var request=UUID.randomUUID();
        care.startWalk(f.member(),f.owned(),place,request);
        assertThat(walkMapper.request(request).orElseThrow().rewardItemId()).isEqualTo(toy);
        // Already-started walks retain their outcome after catalog changes.
        walkPlaces.save(place,Map.of("name","꽃길","active","false","dropChance","0","version","0","weight_"+excluded,"1"));
        returnWalk(f.owned(),request);
        var state=care.walks(f.member());
        assertThat(state.animals().getFirst().walkEndsAt()).isNull();
        assertThat(state.animals().getFirst().fullness()).isEqualTo(70);
        assertThat(state.animals().getFirst().intimacy()).isEqualTo(5);
        assertThat(state.results().getFirst().toyName()).isNotBlank();
        care.walks(f.member()); care.list(f.member());
        assertThat(tileInventory.findByFarmIdAndWorldAssetId(f.farm(),toy).orElseThrow().getQuantity()).isEqualTo(1);
        assertThat(tileInventory.findByFarmIdAndWorldAssetId(f.farm(),excluded)).isEmpty();
        assertThat(care.shop(f.member())).noneMatch(i -> i.type().equals("TOY"));
        assertThat(care.equipment(f.member())).anyMatch(i -> i.id().equals(toy));
        assertThatThrownBy(()->care.buy(f.member(),toy,UUID.randomUUID())).hasMessageContaining("산책");
        assertThat(jdbc.queryForObject("select count(*) from gm_item_purchase",Integer.class)).isZero();
    }
    @Test void walkCanReturnWithoutAToyAndDepartureValidatesHealthFullnessAndPlace() {
        var f=careFixture(); var toy=careItem("toys","walk_empty",3,0); var place=walkPlace(toy,0); var request=UUID.randomUUID();
        jdbc.update("update gm_farm_animal set fullness=29 where farm_animal_id=?",f.owned());
        assertThatThrownBy(()->care.startWalk(f.member(),f.owned(),place,request)).hasMessageContaining("30%");
        jdbc.update("update gm_farm_animal set fullness=30,health=99 where farm_animal_id=?",f.owned());
        assertThatThrownBy(()->care.startWalk(f.member(),f.owned(),place,request)).hasMessageContaining("건강");
        jdbc.update("update gm_farm_animal set health=100 where farm_animal_id=?",f.owned());
        care.startWalk(f.member(),f.owned(),place,request); returnWalk(f.owned(),request);
        var state=care.walks(f.member());
        assertThat(state.animals().getFirst().fullness()).isZero();
        assertThat(state.animals().getFirst().intimacy()).isEqualTo(5);
        assertThat(state.results().getFirst().toyName()).isNull();
        assertThat(tileInventory.findByFarmIdAndWorldAssetId(f.farm(),toy)).isEmpty();
        walkPlaces.save(place,Map.of("name","꽃길","active","false","dropChance","0","version","0"));
        jdbc.update("update gm_farm_animal set fullness=100 where farm_animal_id=?",f.owned());
        assertThatThrownBy(()->care.startWalk(f.member(),f.owned(),place,UUID.randomUUID())).hasMessageContaining("장소");
    }
    @Test void failedWalkRewardRollsBackStatsInventoryAndCompletionReceipt() {
        var f=careFixture(); var toy=careItem("toys","walk_rollback",3,0); var place=walkPlace(toy,100); var request=UUID.randomUUID();
        care.startWalk(f.member(),f.owned(),place,request); returnWalk(f.owned(),request);
        jdbc.execute("alter table gm_inventory add constraint walk_reward_guard check(item_id <> '"+toy+"')");
        try {
            assertThatThrownBy(()->care.walks(f.member())).isInstanceOf(Exception.class);
            assertThat(walkMapper.request(request).orElseThrow().completed()).isFalse();
            assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isZero();
            var animal=ownedAnimals.findById(f.owned()).orElseThrow();
            assertThat(animal.getFullness()).isEqualTo(100); assertThat(animal.getIntimacy()).isZero();
            assertThat(animal.getWalkEndsAt()).isNotNull();
            assertThat(tileInventory.findByFarmIdAndWorldAssetId(f.farm(),toy)).isEmpty();
        } finally { jdbc.execute("alter table gm_inventory drop constraint walk_reward_guard"); }
        care.walks(f.member());
        assertThat(tileInventory.findByFarmIdAndWorldAssetId(f.farm(),toy).orElseThrow().getQuantity()).isEqualTo(1);
    }
    @Test void walkStatsUseDepartureSettingsAndKeepTheSameDepartureConditions() throws Exception {
        var f=careFixture(); var toy=careItem("toys","walk_custom_stats",3,0); var place=walkPlace(toy,0);
        walkPlaces.save(place,Map.of("name","꽃길","active","true","dropChance","0","version","0","fullnessCost","7","intimacyGain","12"));
        mvc.perform(get("/api/client/farm/walks").header("Authorization","Bearer "+f.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.places[0].fullnessCost").value(7))
            .andExpect(jsonPath("$.places[0].intimacyGain").value(12));
        jdbc.update("update gm_farm_animal set intimacy=0,fullness=29 where farm_animal_id=?",f.owned());
        var request=UUID.randomUUID();
        assertThatThrownBy(()->care.startWalk(f.member(),f.owned(),place,request)).hasMessageContaining("30%");
        jdbc.update("update gm_farm_animal set fullness=100,health=99 where farm_animal_id=?",f.owned());
        assertThatThrownBy(()->care.startWalk(f.member(),f.owned(),place,request)).hasMessageContaining("건강");
        jdbc.update("update gm_farm_animal set health=100 where farm_animal_id=?",f.owned());
        care.startWalk(f.member(),f.owned(),place,request);
        walkPlaces.save(place,Map.of("name","꽃길","active","true","dropChance","0","version","1","fullnessCost","100","intimacyGain","0"));
        returnWalk(f.owned(),request);
        var animal=care.walks(f.member()).animals().getFirst();
        assertThat(animal.fullness()).isEqualTo(93); assertThat(animal.intimacy()).isEqualTo(12);
        assertThat(jdbc.queryForObject("select walk_fullness_cost from gm_farm_animal where farm_animal_id=?",Integer.class,f.owned())).isNull();
        care.walks(f.member());
        assertThat(ownedAnimals.findById(f.owned()).orElseThrow().getFullness()).isEqualTo(93);
        var second=UUID.randomUUID(); care.startWalk(f.member(),f.owned(),place,second); returnWalk(f.owned(),second);
        animal=care.walks(f.member()).animals().getFirst();
        assertThat(animal.fullness()).isZero(); assertThat(animal.intimacy()).isEqualTo(12);
    }
    @Test void walkDurationIsConfiguredPerPlaceAndFrozenAtDeparture() throws Exception {
        var f=careFixture();
        mvc.perform(post("/admin/walks").with(user(LOGIN).roles("ADMIN")).with(csrf())
            .param("name","짧은길").param("active","true").param("dropChance","0").param("durationMinutes","15"))
            .andExpect(status().is3xxRedirection());
        var place=walkMapper.places().getFirst();
        assertThat(place.durationMinutes()).isEqualTo(15);
        mvc.perform(get("/api/client/farm/walks").header("Authorization","Bearer "+f.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.places[0].durationMinutes").value(15));
        var request=UUID.randomUUID();
        var animal=care.startWalk(f.member(),f.owned(),place.id(),request).animals().getFirst();
        var walk=walkMapper.request(request).orElseThrow();
        assertThat(java.time.Duration.between(walk.startedAt(),walk.returnsAt()).toSeconds()).isEqualTo(900);
        assertThat(animal.walkEndsAt()).isEqualTo(walk.returnsAt());
        walkPlaces.save(place.id(),Map.of("name","짧은길","active","true","dropChance","0","version","0","durationMinutes","120"));
        assertThat(care.startWalk(f.member(),f.owned(),place.id(),request).animals().getFirst().walkEndsAt()).isEqualTo(walk.returnsAt());
        assertThat(walkMapper.request(request).orElseThrow().returnsAt()).isEqualTo(walk.returnsAt());
        for(var invalid:List.of("0","-1","1441","1.5","")) {
            mvc.perform(post("/admin/walks/"+place.id()).with(user(LOGIN).roles("ADMIN")).with(csrf())
                .param("name","짧은길").param("dropChance","0").param("version","1").param("durationMinutes",invalid))
                .andExpect(status().isOk()).andExpect(content().string(containsString("1~1440 사이 정수")));
        }
        assertThat(walkMapper.place(place.id()).durationMinutes()).isEqualTo(120);
        mvc.perform(get("/admin/walks/"+place.id()).with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"durationMinutes\"")));
    }
    @Test void walkAdminValidatesAndPersistsStatEffects() throws Exception {
        var f=careFixture(); var toy=careItem("toys","walk_stat_admin",3,0); var place=walkPlace(toy,0);
        mvc.perform(get("/admin/walks/new").with(user(LOGIN).roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"fullnessCost\"")))
            .andExpect(content().string(containsString("name=\"intimacyGain\"")));
        for(var invalid:List.of("-1","101","1.5","")) {
            for(var field:List.of("fullnessCost","intimacyGain")) {
                mvc.perform(post("/admin/walks/"+place).with(user(LOGIN).roles("ADMIN")).with(csrf())
                    .param("name","꽃길").param("dropChance","0").param("version","0").param(field,invalid))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("사이 정수")));
            }
        }
        assertThat(walkMapper.place(place).version()).isZero();
        mvc.perform(post("/admin/walks/"+place).with(user(LOGIN).roles("ADMIN")).with(csrf())
            .param("name","꽃길").param("dropChance","0").param("version","0").param("fullnessCost","0").param("intimacyGain","100"))
            .andExpect(status().is3xxRedirection());
        assertThat(walkMapper.place(place).fullnessCost()).isZero();
        assertThat(walkMapper.place(place).intimacyGain()).isEqualTo(100);
        mvc.perform(get("/admin/walks/"+place).with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk());
        mvc.perform(get("/admin/walks").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk());
    }
    @Test void walkAdminConfiguresRewardsWithCsrfValidationAndVersionChecks() throws Exception {
        var f=careFixture(); var toy=careItem("toys","walk_admin",3,0);
        mvc.perform(get("/admin/walks").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk());
        mvc.perform(get("/admin/walks/new").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk()).andExpect(content().string(containsString("장난감 발견 확률")));
        mvc.perform(post("/admin/walks").with(user(LOGIN).roles("ADMIN")).param("name","꽃길")).andExpect(status().isForbidden());
        mvc.perform(post("/admin/walks").with(user(LOGIN).roles("ADMIN")).with(csrf()).param("name","꽃길").param("active","true").param("dropChance","101"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("0~100")));
        mvc.perform(post("/admin/walks").with(user(LOGIN).roles("ADMIN")).with(csrf()).param("name","강변길").param("active","true").param("dropChance","50").param("weight_"+toy,"2"))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("/admin/walks/*"));
        var place=walkPlace(toy,30);
        mvc.perform(get("/admin/walks/"+place).with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk()).andExpect(content().string(containsString("weight_"+toy)));
        walkPlaces.save(place,Map.of("name","숲길","active","true","dropChance","50","version","0","weight_"+toy,"3"));
        assertThat(walkMapper.place(place).dropChance()).isEqualTo(50);
        assertThat(walkMapper.rewards(place).getFirst().weight()).isEqualTo(3);
        assertThatThrownBy(()->walkPlaces.save(place,Map.of("name","옛설정","dropChance","0","version","0"))).hasMessageContaining("다른 창");
        assertThat(walkMapper.place(place).name()).isEqualTo("숲길");
        assertThatThrownBy(()->walkPlaces.save(null,Map.of("name","빈보상","active","true","dropChance","100"))).hasMessageContaining("하나 이상");
    }
    @Test void withdrawalRemovesWalksAtomicallyAndPreservesPlacesOtherMembersAndShelterAnimals() throws Exception {
        var f=careFixture(); var toy=careItem("toys","walk_withdraw",3,0); var place=walkPlace(toy,100); var request=UUID.randomUUID();
        walkPlaces.save(place,Map.of("name","꽃길","active","true","dropChance","100","version","0","durationMinutes","15","weight_"+toy,"1"));
        care.startWalk(f.member(),f.owned(),place,request);
        UUID other=clientAccounts.googleLogin(googleUser("walk-survivor","walk-survivor@example.com",true));
        clientAccounts.createFarm(other,Map.of("name","이웃농장")); var otherFarm=farms.findByMemberId(other).orElseThrow();
        var neighbor=ownedAnimals.saveAndFlush(new FarmAnimal(otherFarm.getId(),f.animal()));
        care.startWalk(other,neighbor.getId(),place,UUID.randomUUID());
        var sheltered=ownedAnimals.saveAndFlush(new FarmAnimal(f.farm(),f.animal()));
        intakeService.release(f.member(),sheltered.getId(),"개인사유");
        jdbc.execute("create table walk_withdraw_guard(farm_id uuid references gm_farm(farm_id))");
        try {
            jdbc.update("insert into walk_withdraw_guard values(?)",f.farm());
            assertThatThrownBy(()->mvc.perform(post("/api/client/me/withdraw").header("Authorization","Bearer "+f.token()).contentType("application/json").content("{\"confirmation\":\"회원탈퇴\"}"))).isInstanceOf(Exception.class);
            assertThat(walkMapper.request(request)).isPresent();
            assertThat(ownedAnimals.findById(f.owned()).orElseThrow().getWalkEndsAt()).isNotNull();
            assertThat(jdbc.queryForObject("select walk_fullness_cost from gm_farm_animal where farm_animal_id=?",Integer.class,f.owned())).isEqualTo(30);
            assertThat(ownedAnimals.findById(sheltered.getId()).orElseThrow().getFarmId()).isEqualTo(f.farm());
        } finally { jdbc.execute("drop table walk_withdraw_guard"); }
        mvc.perform(post("/api/client/me/withdraw").header("Authorization","Bearer "+f.token()).contentType("application/json").content("{\"confirmation\":\"회원탈퇴\"}")).andExpect(status().isNoContent());
        assertThat(walkMapper.request(request)).isEmpty();
        assertThat(walkMapper.place(place).active()).isTrue(); assertThat(walkMapper.rewards(place)).hasSize(1);
        assertThat(walkMapper.place(place).durationMinutes()).isEqualTo(15);
        assertThat(walkMapper.place(place).experienceReward()).isEqualTo(100);
        assertThat(jdbc.queryForObject("select experience_reward from gm_animal_walk where farm_animal_id=?",Integer.class,neighbor.getId())).isEqualTo(100);
        assertThat(ownedAnimals.findById(neighbor.getId()).orElseThrow().getWalkEndsAt()).isNotNull();
        assertThat(ownedAnimals.findById(sheltered.getId()).orElseThrow().getFarmId()).isNull();
        assertThat(jdbc.queryForObject("select walk_intimacy_gain from gm_farm_animal where farm_animal_id=?",Integer.class,neighbor.getId())).isEqualTo(5);
        assertThat(jdbc.queryForObject("select walk_fullness_cost from gm_farm_animal where farm_animal_id=?",Integer.class,sheltered.getId())).isNull();
        assertThat(jdbc.queryForObject("select walk_intimacy_gain from gm_farm_animal where farm_animal_id=?",Integer.class,sheltered.getId())).isNull();
        assertThat(walkMapper.place(place).fullnessCost()).isEqualTo(30);
        assertThat(walkMapper.place(place).intimacyGain()).isEqualTo(5);
        UUID fresh=clientAccounts.googleLogin(googleUser("care-owner","care@example.com",true));
        assertThat(fresh).isNotEqualTo(f.member()); assertThat(care.walks(fresh).results()).isEmpty();
        assertThat(farms.findByMemberId(fresh)).isEmpty();
    }

    @Test void concurrentWalkStartsAndReturnsCannotDuplicateTheTripOrToy() throws Exception {
        var f=careFixture(); var toy=careItem("toys","walk_concurrent",3,0); var place=walkPlace(toy,100); var request=UUID.randomUUID();
        var pool=java.util.concurrent.Executors.newFixedThreadPool(4);
        try {
            var starts=new ArrayList<java.util.concurrent.Future<?>>();
            for(int i=0;i<4;i++) starts.add(pool.submit(()->care.startWalk(f.member(),f.owned(),place,request)));
            for(var task:starts) task.get(15,java.util.concurrent.TimeUnit.SECONDS);
            assertThat(jdbc.queryForObject("select count(*) from gm_animal_walk",Integer.class)).isEqualTo(1);
            returnWalk(f.owned(),request);
            var returns=new ArrayList<java.util.concurrent.Future<?>>();
            for(int i=0;i<4;i++) returns.add(pool.submit(()->care.walks(f.member())));
            for(var task:returns) task.get(15,java.util.concurrent.TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); }
        assertThat(tileInventory.findByFarmIdAndWorldAssetId(f.farm(),toy).orElseThrow().getQuantity()).isEqualTo(1);
        assertThat(ownedAnimals.findById(f.owned()).orElseThrow().getIntimacy()).isEqualTo(5);
        assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isEqualTo(100);
    }
    @Test void releasingAnAlreadyReturnedAnimalSettlesItsToyBeforeSheltering() {
        var f=careFixture(); var toy=careItem("toys","walk_release",3,0); var place=walkPlace(toy,100); var request=UUID.randomUUID();
        care.startWalk(f.member(),f.owned(),place,request); returnWalk(f.owned(),request);
        intakeService.release(f.member(),f.owned(),"개인 사유");
        var animal=ownedAnimals.findById(f.owned()).orElseThrow();
        assertThat(animal.isSheltered()).isTrue(); assertThat(animal.getWalkEndsAt()).isNull();
        assertThat(walkMapper.request(request).orElseThrow().completed()).isTrue();
        assertThat(tileInventory.findByFarmIdAndWorldAssetId(f.farm(),toy).orElseThrow().getQuantity()).isEqualTo(1);
    }
    private void grantToy(UUID farm, UUID toy) { tileInventory.saveAndFlush(new FarmInventoryItem(farm,toy,"TOY",1)); }

    @Test void toyGradesUseFixedOptionsAndInventoryIncludesGradeAndEffect() throws Exception {
        var f=careFixture();
        for(String grade:List.of("일반","특별","희귀","명품")) {
            UUID id=worldService.create("toys",Map.of("code","grade_"+List.of("일반","특별","희귀","명품").indexOf(grade),"name","장난감","active","true","grade",grade,"intimacyGain","5"));
            grantToy(f.farm(),id);
            mvc.perform(get("/admin/toys/"+id).with(user(LOGIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("<select id=\"grade\"")));
        }
        mvc.perform(get("/api/client/farm/tiles").header("Authorization","Bearer "+f.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.grade == '명품')].intimacyGain").value(org.hamcrest.Matchers.contains(5)));
        assertThatThrownBy(()->worldService.create("toys",Map.of("code","bad_grade","name","장난감","grade","전설")))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test void accountOverviewAggregatesOnlyTheAuthenticatedFarmAndHandlesNoFarmAndMaxGrade() throws Exception {
        var f=careFixture();
        var second=ownedAnimals.saveAndFlush(new FarmAnimal(f.farm(),f.animal()));
        jdbc.update("update gm_farm_animal set fullness=30,health=20,intimacy=40 where farm_animal_id=?",second.getId());
        UUID toy=careItem("toys","overview_toy",5,0); grantToy(f.farm(),toy);
        jdbc.update("insert into gm_item_purchase(purchase_id,farm_id,item_id) values(?,?,?)",UUID.randomUUID(),f.farm(),toy);
        UUID stranger=clientAccounts.googleLogin(googleUser("overview-other","overview-other@example.com",true));
        String route="/api/client/me/overview";
        mvc.perform(get(route)).andExpect(status().isUnauthorized());
        mvc.perform(get(route).header("Authorization","Bearer "+clientAccounts.issueSession(stranger)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.sections.length()").value(0)).andExpect(jsonPath("$.email").value("overview-other@example.com"));
        clientAccounts.createFarm(stranger,Map.of("name","별도통계농장")); grantToy(farms.findByMemberId(stranger).orElseThrow().getId(),toy);
        mvc.perform(get(route).header("Authorization","Bearer "+f.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.profile.farmName").value("돌봄농장"))
            .andExpect(jsonPath("$.email").value("care@example.com"))
            .andExpect(jsonPath("$.nextGrade").value("새싹")).andExpect(jsonPath("$.remainingExperience").value("1000"))
            .andExpect(jsonPath("$.species[0].count").value(2)).andExpect(jsonPath("$.activities.length()").value(2))
            .andExpect(jsonPath("$.sections[1].metrics[7].value").value("65.0"))
            .andExpect(jsonPath("$.sections[1].metrics[8].value").value("60.0"))
            .andExpect(jsonPath("$.sections[3].metrics[0].value").value("1"));
        jdbc.update("update gm_farm set grade='PARADISE',experience_points=4620000,total_earned_points=1000000,points=100 where farm_id=?",f.farm());
        mvc.perform(get(route).header("Authorization","Bearer "+f.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.nextGrade").doesNotExist())
            .andExpect(jsonPath("$.remainingExperience").value("0")).andExpect(jsonPath("$.gradeProgress").value(100));
    }

    @Test void withdrawalDeletesPersonalDataPreservesAnonymousShelterAnimalsAndAllowsFreshSignup() throws Exception {
        var f=careFixture();
        care.act(f.member(),f.owned(),"pet",null);
        assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isEqualTo(100);
        gifts.collect(f.member(),readyGift(f).giftId());
        UUID other=clientAccounts.googleLogin(googleUser("withdraw-other","withdraw-other@example.com",true));
        for (UUID agreed : List.of(f.member(), other)) jdbc.update("insert into mb_member_agreement(member_id,terms_version,privacy_version,age_confirmed,accepted_dtm) values(?, 'test', 'test', true, CURRENT_TIMESTAMP)", agreed);
        clientAccounts.createFarm(other,Map.of("name","다른회원농장"));
        gifts.collect(other,gifts.visit(other).giftId());
        jdbc.update("update gm_farm set experience_points=1000,grade='SPROUT' where member_id=?",other);
        String otherToken=clientAccounts.issueSession(other), secondToken=clientAccounts.issueSession(f.member());
        UUID toy=careItem("toys","withdraw_toy",5,0); grantToy(f.farm(),toy);
        UUID grass=ownedGrass(f.member(),2); decorations.place(f.member(),UUID.randomUUID(),grass,0.5);
        var released=ownedAnimals.saveAndFlush(new FarmAnimal(f.farm(),f.animal()));
        care.nameAnimal(f.member(),released.getId(),"개인이름");
        intakeService.release(f.member(),released.getId(),"개인정보가 담긴 사유");
        var intake=intakeService.adminList(0).getFirst(); intakeService.moderate(intake.intakeId(),intake.reason(),true,intake.version());
        jdbc.update("update gm_shelter_intake set reg_dtm=?",Instant.now().minusSeconds(86400));
        intakeService.state(f.member()); intakeService.state(other); shelter.list(other);
        jdbc.update("insert into gm_animal_evolution(evolution_id,farm_animal_id,from_animal_id,to_animal_id) values(?,?,?,?)",UUID.randomUUID(),released.getId(),f.animal(),f.animal());
        String route="/api/client/me/withdraw";
        mvc.perform(post(route).contentType("application/json").content("{\"confirmation\":\"회원탈퇴\"}" )).andExpect(status().isUnauthorized());
        mvc.perform(post(route).header("Authorization","Bearer "+f.token()).contentType("application/json").content("{\"confirmation\":\"삭제\"}" )).andExpect(status().isBadRequest());
        assertThat(members.existsById(f.member())).isTrue();
        mvc.perform(post(route).header("Authorization","Bearer "+f.token()).contentType("application/json").content("{\"confirmation\":\"회원탈퇴\"}" )).andExpect(status().isNoContent());
        assertThat(members.existsById(f.member())).isFalse(); assertThat(farms.findByMemberId(f.member())).isEmpty();
        assertThat(farms.findByMemberId(other).orElseThrow().getExperiencePoints()).isEqualTo(1000);
        assertThat(jdbc.queryForObject("select count(*) from gm_farm_gift where farm_id=?",Integer.class,farms.findByMemberId(other).orElseThrow().getId())).isEqualTo(1);
        assertThat(farms.findByMemberId(other).orElseThrow().getGrade()).isEqualTo(FarmGrade.SPROUT);
        for(String table:List.of("gm_shelter_visitor_day","gm_shelter_daily_visitor","gm_shelter_intake_day","gm_shelter_daily_intake")) {
            assertThat(jdbc.queryForObject("select count(*) from "+table+" where member_id=?",Integer.class,f.member())).isZero();
            assertThat(jdbc.queryForObject("select count(*) from "+table+" where member_id=?",Integer.class,other)).isEqualTo(1);
        }
        for(String table:List.of("mb_member_social","mb_member_session","mb_member_agreement")) assertThat(jdbc.queryForObject("select count(*) from "+table+" where member_id=?",Integer.class,f.member())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from mb_member_agreement where member_id=?",Integer.class,other)).isEqualTo(1);
        for(String table:List.of("gm_farm_gift","gm_inventory","gm_decoration_placement","gm_item_purchase","gm_animal_collection","gm_shelter_adoption")) assertThat(jdbc.queryForObject("select count(*) from "+table+" where farm_id=?",Integer.class,f.farm())).isZero();
        assertThat(ownedAnimals.findById(f.owned())).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from gm_animal_evolution where farm_animal_id=?",Integer.class,released.getId())).isZero();
        var orphan=ownedAnimals.findById(released.getId()).orElseThrow(); assertThat(orphan.getFarmId()).isNull(); assertThat(orphan.getCustomName()).isNull(); assertThat(orphan.isSheltered()).isTrue();
        assertThat(orphan.getDailyCheckedAt()).isAfter(Instant.now().minusSeconds(60));
        var kept=intakeService.adminList(0).getFirst(); assertThat(kept.intakeId()).isEqualTo(intake.intakeId()); assertThat(kept.published()).isTrue(); assertThat(kept.reason()).isEqualTo("새 가족을 기다리고 있어요."); assertThat(kept.name()).isNotEqualTo("개인이름");
        for(String oldToken:List.of(f.token(),secondToken)) mvc.perform(get("/api/client/me").header("Authorization","Bearer "+oldToken)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/client/me").header("Authorization","Bearer "+otherToken)).andExpect(status().isOk());
        mvc.perform(post("/api/client/shelter/intakes").header("Authorization","Bearer "+otherToken).contentType("application/json").content("{\"id\":\""+released.getId()+"\",\"reason\":\"test\"}")).andExpect(status().isNotFound());
        assertThat(worldAssets.existsById(toy)).isTrue(); assertThat(animals.existsById(f.animal())).isTrue();
        UUID fresh=clientAccounts.googleLogin(googleUser("care-owner","care@example.com",true)); assertThat(fresh).isNotEqualTo(f.member());
        for(String table:List.of("gm_shelter_visitor_day","gm_shelter_daily_visitor","gm_shelter_intake_day","gm_shelter_daily_intake"))
            assertThat(jdbc.queryForObject("select count(*) from "+table+" where member_id=?",Integer.class,fresh)).isZero();
        assertThat(clientAccounts.profile(fresh).get("farmName")).isNull();
        clientAccounts.createFarm(fresh,Map.of("name","돌봄농장"));
        assertThat(farms.findByMemberId(fresh).orElseThrow().getExperiencePoints()).isZero();
        assertThat(gifts.visit(fresh).giftId()).isNotNull();
        assertThat(gifts.visit(fresh).remaining()).isEqualTo(5);
        assertThat(jdbc.queryForObject("select count(*) from gm_farm_gift where farm_id=?",Integer.class,farms.findByMemberId(fresh).orElseThrow().getId())).isZero();
        assertThat(clientAccounts.profile(fresh).get("farmGrade")).isEqualTo("SEED"); assertThat(clientAccounts.profile(fresh).get("points")).isEqualTo("0");
        assertThat(care.list(fresh)).isEmpty();
    }
    @Test void withdrawalWorksWithoutFarm() throws Exception {
        UUID member=clientAccounts.googleLogin(googleUser("empty-withdraw","empty-withdraw@example.com",true));
        createAnimal("no_farm_visitor"); shelter.list(member); intakeService.state(member);
        mvc.perform(post("/api/client/me/withdraw").header("Authorization","Bearer "+clientAccounts.issueSession(member)).contentType("application/json").content("{\"confirmation\":\"회원탈퇴\"}")).andExpect(status().isNoContent());
        assertThat(members.existsById(member)).isFalse();
        for(String table:List.of("gm_shelter_visitor_day","gm_shelter_daily_visitor","gm_shelter_intake_day","gm_shelter_daily_intake"))
            assertThat(jdbc.queryForObject("select count(*) from "+table+" where member_id=?",Integer.class,member)).isZero();
    }

    @Test void withdrawalRollsBackAllChangesWhenANewForeignKeyBlocksDeletion() throws Exception {
        var f=careFixture();
        var gift=readyGift(f);
        care.act(f.member(),f.owned(),"pet",null);
        care.nameAnimal(f.member(),f.owned(),"원래이름");
        intakeService.release(f.member(),f.owned(),"원래 사유");
        jdbc.update("update gm_shelter_intake set published=true,reg_dtm=?",Instant.now().minusSeconds(86400));
        intakeService.state(f.member());
        jdbc.execute("create table withdrawal_test_guard (farm_id uuid references gm_farm(farm_id))");
        try {
            jdbc.update("insert into withdrawal_test_guard(farm_id) values(?)",f.farm());
            assertThatThrownBy(()->mvc.perform(post("/api/client/me/withdraw").header("Authorization","Bearer "+f.token()).contentType("application/json").content("{\"confirmation\":\"회원탈퇴\"}")))
                .isInstanceOf(Exception.class);
            assertThat(members.existsById(f.member())).isTrue(); assertThat(farms.findById(f.farm())).isPresent();
            assertThat(farms.findById(f.farm()).orElseThrow().getExperiencePoints()).isEqualTo(100);
            for(String table:List.of("gm_shelter_visitor_day","gm_shelter_daily_visitor","gm_shelter_intake_day","gm_shelter_daily_intake"))
                assertThat(jdbc.queryForObject("select count(*) from "+table+" where member_id=?",Integer.class,f.member())).isEqualTo(1);
            var entry=ownedAnimals.findById(f.owned()).orElseThrow(); assertThat(entry.getFarmId()).isEqualTo(f.farm()); assertThat(entry.getCustomName()).isEqualTo("원래이름");
            assertThat(intakeService.adminList(0).getFirst().reason()).isEqualTo("원래 사유");
            assertThat(gifts.visit(f.member()).giftId()).isEqualTo(gift.giftId());
            mvc.perform(get("/api/client/me").header("Authorization","Bearer "+f.token())).andExpect(status().isOk());
        } finally { jdbc.execute("drop table withdrawal_test_guard"); }
    }

    @Autowired com.tinydays.backend.service.board.BoardService board;
    @Test void boardAdminCrudRequiresAdminAndCsrfAndUsesRadioCategories() throws Exception {
        mvc.perform(get("/admin/board")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/board/new").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("type=\"radio\""))).andExpect(content().string(containsString("공지사항"))).andExpect(content().string(containsString("업데이트")));
        mvc.perform(post("/admin/board").with(user(LOGIN).roles("ADMIN")).param("category","NOTICE").param("title","제목").param("content","내용")).andExpect(status().isForbidden());
        mvc.perform(post("/admin/board").with(user(LOGIN).roles("ADMIN")).with(csrf()).param("category","BAD").param("title","제목").param("content","내용"))
            .andExpect(status().isOk()).andExpect(model().attributeExists("error"));
        assertThat(board.list(true,0).totalElements()).isZero();
        var response=mvc.perform(post("/admin/board").with(user(LOGIN).roles("ADMIN")).with(csrf()).param("category","NOTICE").param("title","공지 제목").param("content","<script>alert(1)</script>\n둘째 줄").param("published","true"))
            .andExpect(status().is3xxRedirection()).andReturn().getResponse();
        String route=response.getRedirectedUrl(); UUID id=UUID.fromString(route.substring(route.lastIndexOf('/')+1));
        mvc.perform(get("/admin/board").with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk()).andExpect(content().string(containsString("공지 제목")));
        mvc.perform(get(route).with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk()).andExpect(content().string(containsString("&lt;script&gt;")));
        mvc.perform(post(route).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("version","0").param("category","UPDATE").param("title","변경 제목").param("content","변경 내용").param("published","true"))
            .andExpect(status().is3xxRedirection());
        assertThat(board.get(id,false).category().name()).isEqualTo("UPDATE");
        mvc.perform(post(route).with(user(LOGIN).roles("ADMIN")).with(csrf()).param("version","0").param("category","GENERAL").param("title","오래된 수정").param("content","수정"))
            .andExpect(status().isOk()).andExpect(model().attributeExists("error"));
        mvc.perform(post(route+"/delete").with(user(LOGIN).roles("ADMIN")).with(csrf()).param("version","0")).andExpect(redirectedUrl(route)).andExpect(flash().attributeExists("error"));
        mvc.perform(post(route+"/delete").with(user(LOGIN).roles("ADMIN")).with(csrf()).param("version","1")).andExpect(redirectedUrl("/admin/board"));
        mvc.perform(get("/api/client/posts/"+id)).andExpect(status().isNotFound());
    }
    @Test void publicBoardIsReadOnlyAndPaginatesSevenPublishedPostsAndSurvivesWithdrawal() throws Exception {
        UUID hidden=board.create(Map.of("category","GENERAL","title","비공개","content","비밀"));
        for(int n=0;n<9;n++) {
            UUID id=board.create(Map.of("category",List.of("NOTICE","EVENT","UPDATE","GENERAL").get(n%4),"title","게시물 "+n,"content","내용 "+n,"published","true"));
            jdbc.update("update gm_board_post set reg_dtm=? where post_id=?",java.sql.Timestamp.from(Instant.now().plusSeconds(n*10)),id);
        }
        mvc.perform(get("/api/client/posts")).andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(7))
            .andExpect(jsonPath("$.totalElements").value(9)).andExpect(jsonPath("$.totalPages").value(2)).andExpect(jsonPath("$.items[0].title").value("게시물 8"));
        mvc.perform(get("/api/client/posts?category=NOTICE")).andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(3)).andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.items[*].category").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("NOTICE"))));
        mvc.perform(get("/api/client/posts?category=EVENT")).andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(2));
        mvc.perform(get("/api/client/posts?category=BAD")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/client/posts?page=1")).andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(2)).andExpect(jsonPath("$.items[0].title").value("게시물 1"));
        mvc.perform(get("/api/client/posts?page=999999")).andExpect(status().isOk()).andExpect(jsonPath("$.page").value(1));
        mvc.perform(get("/api/client/posts/"+hidden)).andExpect(status().isNotFound());
        mvc.perform(post("/api/client/posts").contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
        var f=careFixture();
        mvc.perform(post("/api/client/me/withdraw").header("Authorization","Bearer "+f.token()).contentType("application/json").content("{\"confirmation\":\"회원탈퇴\"}")).andExpect(status().isNoContent());
        assertThat(board.list(true,0).totalElements()).isEqualTo(10);
        assertThatThrownBy(()->board.create(Map.of("category","GENERAL","title"," ","content","내용"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void postViewsIncrementOnPublicDetailOnlyAndDoNotAffectEditingVersion() throws Exception {
        UUID id=board.create(Map.of("category","NOTICE","title","조회수","content","내용","published","true"));
        assertThat(board.get(id,true).views()).isZero();
        mvc.perform(get("/api/client/posts")).andExpect(status().isOk());
        mvc.perform(get("/admin/board/"+id).with(user(LOGIN).roles("ADMIN"))).andExpect(status().isOk());
        assertThat(board.get(id,true).views()).isZero();
        for(int n=1;n<=2;n++) mvc.perform(get("/api/client/posts/"+id)).andExpect(status().isOk()).andExpect(jsonPath("$.views").value(n));
        assertThat(board.get(id,true).version()).isZero();
        board.update(id,Map.of("version","0","category","NOTICE","title","조회수","content","내용"));
        mvc.perform(get("/api/client/posts/"+id)).andExpect(status().isNotFound());
        assertThat(board.get(id,true).views()).isEqualTo(2);
    }

    @Test void shelterSelectsThreeDistinctBasicVisitorsAndAllowsEachOnceWithinCapacity() {
        UUID member=clientAccounts.googleLogin(googleUser("three-visitors","three-visitors@example.com",true));
        clientAccounts.createFarm(member,Map.of("name","세마리농장"));
        for(int n=0;n<5;n++)createAnimal("visitor_three_"+n);
        UUID parent=animals.findAll().getFirst().getId();
        UUID child=service.createChild(parent,Map.of("code","no_child_visitor","name","하위","active","true","probability","100"));
        var first=shelter.list(member); assertThat(first).hasSize(3); assertThat(first.stream().map(AnimalShelterService.Visitor::id).distinct()).hasSize(3);
        assertThat(first).noneMatch(a->a.id().equals(child));
        assertThat(shelter.list(member)).isEqualTo(first);
        createAnimal("visitor_added_later"); assertThat(shelter.list(member)).isEqualTo(first);
        for(var visitor:first) { shelter.adopt(member,visitor.id()); shelter.adopt(member,visitor.id()); }
        assertThat(care.list(member)).hasSize(3); assertThat(shelter.list(member)).allMatch(AnimalShelterService.Visitor::owned);
        UUID notSelected=animals.findAll().stream().filter(a->a.getParentAnimalId()==null&&first.stream().noneMatch(v->v.id().equals(a.getId()))).findFirst().orElseThrow().getId();
        assertThatThrownBy(()->shelter.adopt(member,notSelected)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }

    @Test void intakeAdoptionReturnsCapacityReasonAndLeavesAnimalAvailableAfterRejection() throws Exception {
        var donor=careFixture();
        intakeService.release(donor.member(),donor.owned(),"새 가족");
        jdbc.update("update gm_shelter_intake set published=true,reg_dtm=?",Instant.now().minusSeconds(86400));
        UUID member=clientAccounts.googleLogin(googleUser("capacity-adopter","capacity-adopter@example.com",true));
        clientAccounts.createFarm(member,Map.of("name","한도입양농장"));
        UUID farm=farms.findByMemberId(member).orElseThrow().getId();
        String token=clientAccounts.issueSession(member);
        jdbc.update("update gm_farm set grade='SPROUT' where farm_id=?",farm);
        for(int n=0;n<6;n++) ownedAnimals.saveAndFlush(new FarmAnimal(farm,donor.animal()));
        UUID intake=intakeService.state(member).entries().getFirst().intakeId();
        String route="/api/client/shelter/intakes/"+intake+"/adopt";
        mvc.perform(post(route).header("Authorization","Bearer "+token))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value("새싹 등급은 동물을 6마리까지 보유할 수 있어요. 등급을 올리거나 보호소로 보내 자리를 마련해주세요."));
        assertThat(ownedAnimals.findByFarmId(farm)).hasSize(6);
        assertThat(jdbc.queryForObject("select adopted_dtm from gm_shelter_intake where intake_id=?",java.sql.Timestamp.class,intake)).isNull();
        assertThat(jdbc.queryForObject("select count(*) from gm_shelter_intake_adoption where farm_id=?",Integer.class,farm)).isZero();
        intakeService.release(member,ownedAnimals.findByFarmId(farm).getFirst().getId(),"자리 마련");
        mvc.perform(post(route).header("Authorization","Bearer "+token)).andExpect(status().isOk());
        assertThat(ownedAnimals.findByFarmId(farm)).hasSize(6);
    }

    @Test void intakeAdoptionIsLimitedPerDayAndPreservesTransferredAnimalsThroughWithdrawal() throws Exception {
        var donor=careFixture();
        for(int n=0;n<5;n++) { var a=ownedAnimals.saveAndFlush(new FarmAnimal(donor.farm(),donor.animal())); intakeService.release(donor.member(),a.getId(),"새 가족"); }
        jdbc.update("update gm_shelter_intake set published=true,reg_dtm=?",Instant.now().minusSeconds(86400));
        UUID member=clientAccounts.googleLogin(googleUser("intake-adopter","intake-adopter@example.com",true));
        clientAccounts.createFarm(member,Map.of("name","입양농장"));
        String token=clientAccounts.issueSession(member);
        var state=intakeService.state(member); assertThat(state.entries()).hasSize(3); assertThat(state.canAdopt()).isTrue();
        UUID first=state.entries().get(0).intakeId(),second=state.entries().get(1).intakeId();
        mvc.perform(post("/api/client/shelter/intakes/"+first+"/adopt").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(jsonPath("$.canAdopt").value(false));
        intakeService.adopt(member,first); assertThat(care.list(member)).hasSize(1);
        assertThatThrownBy(()->intakeService.adopt(member,second)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        mvc.perform(post("/api/client/shelter/intakes/"+second+"/adopt").header("Authorization","Bearer "+token))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("새 가족을 기다리는 동물은 하루 한 마리만 데려갈 수 있어요."));
        UUID other=clientAccounts.googleLogin(googleUser("other-intake-adopter","other-intake-adopter@example.com",true)); clientAccounts.createFarm(other,Map.of("name","또입양농장"));
        assertThatThrownBy(()->intakeService.adopt(other,first)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        jdbc.update("insert into gm_shelter_intake_day(member_id,visit_date) select ?,visit_date from gm_shelter_intake_day where member_id=?",other,member);
        jdbc.update("insert into gm_shelter_daily_intake(member_id,visit_date,intake_id,display_order) select ?,visit_date,intake_id,display_order from gm_shelter_daily_intake where member_id=?",other,member);
        intakeService.adopt(other,second); assertThat(care.list(other)).hasSize(1);
        assertThat(intakeService.state(member).entries()).anyMatch(e->e.intakeId().equals(first)&&e.adopted());
        jdbc.update("update gm_shelter_intake_adoption set visit_date=? where farm_id=?",java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusDays(1),farms.findByMemberId(member).orElseThrow().getId());
        jdbc.update("delete from gm_shelter_intake_day");
        var refreshed=intakeService.state(member); assertThat(refreshed.canAdopt()).isTrue(); assertThat(refreshed.entries()).hasSize(3).noneMatch(e->e.intakeId().equals(first)||e.intakeId().equals(second));
        assertThat(intakeService.state(member)).isEqualTo(refreshed);
        mvc.perform(post("/api/client/me/withdraw").header("Authorization","Bearer "+donor.token()).contentType("application/json").content("{\"confirmation\":\"회원탈퇴\"}")).andExpect(status().isNoContent());
        assertThat(care.list(member)).hasSize(1); assertThat(care.list(other)).hasSize(1);
        UUID farm=farms.findByMemberId(member).orElseThrow().getId();
        mvc.perform(post("/api/client/me/withdraw").header("Authorization","Bearer "+token).contentType("application/json").content("{\"confirmation\":\"회원탈퇴\"}")).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("select count(*) from gm_shelter_intake_adoption where farm_id=?",Integer.class,farm)).isZero();
        assertThat(jdbc.queryForObject("select adopted_dtm is not null from gm_shelter_intake where intake_id=?",Boolean.class,first)).isTrue();
        assertThat(jdbc.queryForObject("select adopted_animal_id from gm_shelter_intake where intake_id=?",UUID.class,first)).isNull();
    }
    @Test void simultaneousIntakeAdoptionsCannotGiveTheSameAnimalToTwoFarms() throws Exception {
        var donor=careFixture(); intakeService.release(donor.member(),donor.owned(),"새 가족");
        jdbc.update("update gm_shelter_intake set published=true,reg_dtm=?",Instant.now().minusSeconds(86400));
        UUID intake=intakeService.adminList(0).getFirst().intakeId();
        var membersToAdopt=new ArrayList<UUID>();
        for(int n=0;n<2;n++){ UUID m=clientAccounts.googleLogin(googleUser("intake-race-"+n,"intake-race-"+n+"@example.com",true)); clientAccounts.createFarm(m,Map.of("name","입양경합"+n));membersToAdopt.add(m); }
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var tasks=membersToAdopt.stream().map(m->pool.submit(()->{try{intakeService.adopt(m,intake);return 1;}catch(org.springframework.web.server.ResponseStatusException expected){return 0;}})).toList();
            int successes=0;for(var task:tasks)successes+=task.get(20,java.util.concurrent.TimeUnit.SECONDS);assertThat(successes).isEqualTo(1);
        }
        assertThat(membersToAdopt.stream().mapToInt(m->care.list(m).size()).sum()).isEqualTo(1);
    }

    private UUID createAnimal(String code) { return service.create(Map.of("code", code, "name", "쿼카", "description", "", "active", "true")); }
    private MockMultipartFile png() throws Exception {
        var output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(64, 16, BufferedImage.TYPE_INT_ARGB), "png", output);
        return new MockMultipartFile("file", "sprite.png", "image/png", output.toByteArray());
    }
    private org.springframework.test.web.servlet.ResultActions upload(UUID id, MockMultipartFile file, String count) throws Exception {
        return mvc.perform(multipart("/admin/animals/" + id + "/assets").file(file)
            .param("stage", "1").param("action", "IDLE").param("frameWidth", "16").param("frameHeight", "16")
            .param("frameCount", count).param("fps", "6").with(user(LOGIN).roles("ADMIN")).with(csrf()));
    }

    private void basketAnimalImage(CareFixture f) {
        var asset=new AnimalAsset(f.animal(),1,AnimalAction.IDLE);
        asset.replace("basket-test.png",16,16,16,16,1,1,100);
        assets.saveAndFlush(asset);
    }
    @Test void basketPickupAndOpeningAreAtomicIdempotentAndScopedToOwner() throws Exception {
        var f=careFixture(); basketAnimalImage(f);
        var first=baskets.visit(f.member());
        UUID source=com.tinydays.backend.service.farm.AnimalBasketService.sourceId(first.arrivalAt());
        mvc.perform(post("/api/client/farm/baskets/visit")).andExpect(status().isUnauthorized());
        var received=baskets.collect(f.member(),source);
        UUID id=received.baskets().getFirst().id();
        UUID other=clientAccounts.googleLogin(googleUser("basket-other","basket-other@example.com",true));
        clientAccounts.createFarm(other,Map.of("name","바구니다른농장"));
        assertThatThrownBy(()->baskets.open(other,id)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(baskets.visit(other).baskets()).isEmpty();
        for(int i=0;i<2;i++) mvc.perform(post("/api/client/farm/baskets/"+id+"/open").header("Authorization","Bearer "+f.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.baskets.length()").value(0));
        assertThat(ownedAnimals.findByFarmId(f.farm())).hasSize(2);
        assertThat(farms.findById(f.farm()).orElseThrow().getPoints()).isZero();
        assertThat(baskets.collect(f.member(),source).baskets()).isEmpty();
        assertThat(ownedAnimals.findByFarmId(f.farm())).hasSize(2);
        jdbc.update("update mb_member_session set expires_dtm=? where member_id=?",Instant.now().minusSeconds(1),f.member());
        mvc.perform(post("/api/client/farm/baskets/visit").header("Authorization","Bearer "+f.token())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/client/farm/baskets/"+source+"/collect").header("Authorization","Bearer "+f.token())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/client/farm/baskets/"+id+"/open").header("Authorization","Bearer "+f.token())).andExpect(status().isUnauthorized());
    }
    @Test void basketOpeningAndPickupRollBackEntirelyOnPersistenceFailure() {
        var f=careFixture(); basketAnimalImage(f); var first=baskets.visit(f.member());
        UUID source=com.tinydays.backend.service.farm.AnimalBasketService.sourceId(first.arrivalAt());
        jdbc.execute("alter table gm_basket_schedule add constraint basket_schedule_guard check(first_basket=true)");
        try {
            assertThatThrownBy(()->baskets.collect(f.member(),source)).isInstanceOf(Exception.class);
            assertThat(baskets.visit(f.member()).baskets()).isEmpty();
            assertThat(baskets.visit(f.member()).first()).isTrue();
        } finally { jdbc.execute("alter table gm_basket_schedule drop constraint basket_schedule_guard"); }
        UUID id=baskets.collect(f.member(),source).baskets().getFirst().id();
        jdbc.execute("alter table gm_animal_basket add constraint basket_open_guard check(opened_dtm is null)");
        try {
            assertThatThrownBy(()->baskets.open(f.member(),id)).isInstanceOf(Exception.class);
            assertThat(ownedAnimals.findByFarmId(f.farm())).hasSize(1);
            assertThat(baskets.visit(f.member()).baskets()).hasSize(1);
        } finally { jdbc.execute("alter table gm_animal_basket drop constraint basket_open_guard"); }
        baskets.open(f.member(),id);
        assertThat(ownedAnimals.findByFarmId(f.farm())).hasSize(2);
    }
    @Test void basketWithdrawalRollsBackAndThenDeletesOnlyOwnersScheduleAndBaskets() throws Exception {
        var f=careFixture();
        var first=baskets.visit(f.member());
        baskets.collect(f.member(),com.tinydays.backend.service.farm.AnimalBasketService.sourceId(first.arrivalAt()));
        UUID other=clientAccounts.googleLogin(googleUser("basket-survivor","basket-survivor@example.com",true));
        clientAccounts.createFarm(other,Map.of("name","남는바구니농장"));
        var otherDrop=baskets.visit(other);
        var otherState=baskets.collect(other,com.tinydays.backend.service.farm.AnimalBasketService.sourceId(otherDrop.arrivalAt()));
        jdbc.execute("create table basket_withdraw_guard(farm_id uuid references gm_farm(farm_id))");
        try {
            jdbc.update("insert into basket_withdraw_guard values(?)",f.farm());
            assertThatThrownBy(()->mvc.perform(post("/api/client/me/withdraw").header("Authorization","Bearer "+f.token()).contentType("application/json").content("{\"confirmation\":\"회원탈퇴\"}"))).isInstanceOf(Exception.class);
            assertThat(baskets.visit(f.member()).baskets()).hasSize(1);
            assertThat(clientAccounts.authenticate(f.token())).isEqualTo(f.member());
        } finally { jdbc.execute("drop table basket_withdraw_guard"); }
        mvc.perform(post("/api/client/me/withdraw").header("Authorization","Bearer "+f.token()).contentType("application/json").content("{\"confirmation\":\"회원탈퇴\"}")).andExpect(status().isNoContent());
        for(String table:List.of("gm_animal_basket","gm_basket_schedule"))
            assertThat(jdbc.queryForObject("select count(*) from "+table+" where farm_id=?",Integer.class,f.farm())).isZero();
        assertThat(baskets.visit(other).baskets()).isEqualTo(otherState.baskets());
        assertThat(animals.existsById(f.animal())).isTrue();
        assertThatThrownBy(()->baskets.visit(f.member())).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
    @Test void simultaneousBasketPickupAndOpeningCreateOneAnimal() throws Exception {
        var f=careFixture(); basketAnimalImage(f); var first=baskets.visit(f.member());
        UUID source=com.tinydays.backend.service.farm.AnimalBasketService.sourceId(first.arrivalAt());
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(4)) {
            var tasks=new ArrayList<java.util.concurrent.Future<?>>();
            for(int i=0;i<4;i++) tasks.add(executor.submit(()->baskets.collect(f.member(),source)));
            for(var task:tasks) task.get();
            var pending=baskets.visit(f.member()).baskets(); assertThat(pending).hasSize(1);
            tasks.clear();
            for(int i=0;i<4;i++) tasks.add(executor.submit(()->baskets.open(f.member(),pending.getFirst().id())));
            for(var task:tasks) task.get();
        }
        assertThat(ownedAnimals.findByFarmId(f.farm())).hasSize(2);
        assertThat(baskets.visit(f.member()).baskets()).isEmpty();
    }

    @Test void basketsReserveShelterAdoptionCapacityAndNoFarmAccountsCreateNoBaskets() throws Exception {
        var f=careFixture();
        intakeService.release(f.member(),f.owned(),"새 가족을 찾아요");
        jdbc.update("update gm_shelter_intake set published=true,reg_dtm=?",Instant.now().minusSeconds(86400));
        UUID receiver=clientAccounts.googleLogin(googleUser("basket-capacity","basket-capacity@example.com",true));
        assertThatThrownBy(()->baskets.visit(receiver)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(jdbc.queryForObject("select count(*) from gm_basket_schedule",Integer.class)).isZero();
        clientAccounts.createFarm(receiver,Map.of("name","바구니한도농장"));
        UUID farm=farms.findByMemberId(receiver).orElseThrow().getId();
        for(int i=0;i<3;i++) {
            if(i>0) jdbc.update("update gm_basket_schedule set arrival_dtm=? where farm_id=?",java.sql.Timestamp.from(Instant.now().minusSeconds(i)),farm);
            var drop=baskets.visit(receiver);
            baskets.collect(receiver,com.tinydays.backend.service.farm.AnimalBasketService.sourceId(drop.arrivalAt()));
        }
        jdbc.update("update gm_basket_schedule set arrival_dtm=? where farm_id=?",java.sql.Timestamp.from(Instant.now().minusSeconds(4)),farm);
        var fullDrop=baskets.visit(receiver);
        UUID fullSource=com.tinydays.backend.service.farm.AnimalBasketService.sourceId(fullDrop.arrivalAt());
        mvc.perform(post("/api/client/farm/baskets/"+fullSource+"/collect").header("Authorization","Bearer "+clientAccounts.issueSession(receiver)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value("동물칸이 가득 차서 바구니를 받을 수 없어요. 먼저 빈자리를 마련해주세요."));
        assertThat(baskets.visit(receiver).arrivalAt()).isEqualTo(fullDrop.arrivalAt());
        var intake=intakeService.state(receiver).entries().getFirst();
        assertThatThrownBy(()->intakeService.adopt(receiver,intake.intakeId())).hasMessageContaining("3마리");
        assertThat(ownedAnimals.findByFarmId(farm)).isEmpty();
        assertThat(baskets.visit(receiver).baskets()).hasSize(3);
    }
}
