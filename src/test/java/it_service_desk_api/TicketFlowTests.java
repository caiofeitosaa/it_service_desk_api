package it_service_desk_api;

import com.jayway.jsonpath.JsonPath;
import it_service_desk_api.entities.Users;
import it_service_desk_api.entities.enums.Roles;
import it_service_desk_api.repositories.TicketCommentsRepository;
import it_service_desk_api.repositories.TicketsRepository;
import it_service_desk_api.repositories.UsersRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Covers the role and ownership rules of the admin and ticket endpoints.
@SpringBootTest(properties = {
		"api.security.token.secret=local-test-secret-with-at-least-32-characters",
		"spring.datasource.url=jdbc:h2:mem:ticket_flow;MODE=MySQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.driver-class-name=org.h2.Driver",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class TicketFlowTests {

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private UsersRepository usersRepository;
	@Autowired
	private TicketsRepository ticketsRepository;
	@Autowired
	private TicketCommentsRepository commentsRepository;
	@Autowired
	private PasswordEncoder passwordEncoder;

	private Long techId;
	private Long adminId;

	@BeforeEach
	void createUsers() {
		save("owner@example.com", Roles.USER);
		save("other@example.com", Roles.USER);
		techId = save("tech@example.com", Roles.TECHNICIAN);
		adminId = save("admin@example.com", Roles.ADMIN);
	}

	@AfterEach
	void cleanUp() {
		commentsRepository.deleteAll();
		ticketsRepository.deleteAll();
		usersRepository.deleteAll();
	}

	@Test
	void ticketLifecycleRespectsRolesAndOwnership() throws Exception {
		mockMvc.perform(post("/tickets").with(as("owner@example.com", "USER"))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"title\":\"VPN down\",\"description\":\"Cannot connect\",\"priority\":\"HIGH\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("OPEN"));
		Long id = ticketsRepository.findAll().get(0).getId();

		// Another user cannot see it, and a regular user cannot assign or change it.
		mockMvc.perform(get("/tickets/" + id).with(as("other@example.com", "USER"))).andExpect(status().isNotFound());
		mockMvc.perform(put("/tickets/" + id + "/assign").with(as("owner@example.com", "USER")))
				.andExpect(status().isForbidden());

		// A technician takes it, which moves it to IN_PROGRESS.
		mockMvc.perform(put("/tickets/" + id + "/assign").with(as("tech@example.com", "TECHNICIAN")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("IN_PROGRESS"))
				.andExpect(jsonPath("$.technicianId").value(techId))
				.andExpect(jsonPath("$.technicianName").value("Test"));

		mockMvc.perform(put("/tickets/" + id + "/status").with(as("tech@example.com", "TECHNICIAN"))
						.contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CLOSED\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.closedDateTime").exists());
	}

	@Test
	void adminEndpointsAreAdminOnly() throws Exception {
		String body = "{\"name\":\"New Tech\",\"email\":\"new@example.com\",\"password\":\"securePass123\",\"role\":\"TECHNICIAN\"}";

		mockMvc.perform(post("/admin/users").with(as("owner@example.com", "USER"))
				.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
		mockMvc.perform(post("/admin/users").with(as("admin@example.com", "ADMIN"))
						.contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.role").value("TECHNICIAN"));
	}

	@Test
	void frontendLoadsWithoutToken() throws Exception {
		for (String file : new String[]{"/index.html", "/app.js", "/styles.css"}) {
			mockMvc.perform(get(file)).andExpect(status().isOk());
		}
		mockMvc.perform(get("/tickets")).andExpect(status().isUnauthorized());
	}

	// Uses a real login token (not the mocked jwt()) to prove roles are read from the database per request.
	@Test
	void roleChangesApplyImmediatelyToExistingTokens() throws Exception {
		Long bossId = usersRepository.save(
				new Users("Boss", "boss@example.com", passwordEncoder.encode("bossPass123"), Roles.ADMIN)).getId();
		String login = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\":\"boss@example.com\",\"password\":\"bossPass123\"}"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		String bearer = "Bearer " + JsonPath.read(login, "$.accessToken");

		mockMvc.perform(get("/admin/users").header("Authorization", bearer)).andExpect(status().isOk());

		mockMvc.perform(put("/admin/users/" + bossId + "/role").with(as("admin@example.com", "ADMIN"))
						.contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"USER\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.role").value("USER"));

		// The same, still unexpired token has lost admin access.
		mockMvc.perform(get("/admin/users").header("Authorization", bearer)).andExpect(status().isForbidden());

		// Admins cannot change their own role, and non-admins cannot change anyone's.
		mockMvc.perform(put("/admin/users/" + adminId + "/role").with(as("admin@example.com", "ADMIN"))
						.contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"USER\"}"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(put("/admin/users/" + bossId + "/role").with(as("tech@example.com", "TECHNICIAN"))
						.contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void adminDeletesUsersWithoutLosingTickets() throws Exception {
		Long ticketId = openTicket("owner@example.com");
		mockMvc.perform(put("/tickets/" + ticketId + "/assign").with(as("tech@example.com", "TECHNICIAN")))
				.andExpect(status().isOk());
		Long ownerId = usersRepository.findByEmail("owner@example.com").orElseThrow().getId();
		Long otherId = usersRepository.findByEmail("other@example.com").orElseThrow().getId();

		// Only admins delete, never themselves, and never someone who opened tickets.
		mockMvc.perform(delete("/admin/users/" + otherId).with(as("tech@example.com", "TECHNICIAN")))
				.andExpect(status().isForbidden());
		mockMvc.perform(delete("/admin/users/" + adminId).with(as("admin@example.com", "ADMIN")))
				.andExpect(status().isBadRequest());
		mockMvc.perform(delete("/admin/users/" + ownerId).with(as("admin@example.com", "ADMIN")))
				.andExpect(status().isConflict());

		mockMvc.perform(delete("/admin/users/" + otherId).with(as("admin@example.com", "ADMIN")))
				.andExpect(status().isNoContent());
		mockMvc.perform(delete("/admin/users/" + otherId).with(as("admin@example.com", "ADMIN")))
				.andExpect(status().isNotFound());

		// Deleting the assigned technician unassigns the ticket and puts it back in the queue.
		mockMvc.perform(delete("/admin/users/" + techId).with(as("admin@example.com", "ADMIN")))
				.andExpect(status().isNoContent());
		mockMvc.perform(get("/tickets/" + ticketId).with(as("owner@example.com", "USER")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("OPEN"))
				.andExpect(jsonPath("$.technicianId").doesNotExist());
	}

	@Test
	void everyRoleCanChangeOwnName() throws Exception {
		Long ticketId = openTicket("owner@example.com");

		for (String[] account : new String[][]{
				{"owner@example.com", "USER"}, {"tech@example.com", "TECHNICIAN"}, {"admin@example.com", "ADMIN"}}) {
			mockMvc.perform(put("/users/me").with(as(account[0], account[1]))
							.contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"  Renamed " + account[1] + "  \"}"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.email").value(account[0]))
					.andExpect(jsonPath("$.name").value("Renamed " + account[1]));
		}

		mockMvc.perform(get("/tickets/" + ticketId).with(as("owner@example.com", "USER")))
				.andExpect(jsonPath("$.requesterName").value("Renamed USER"));
		mockMvc.perform(put("/users/me").with(as("owner@example.com", "USER"))
						.contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"   \"}"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(put("/users/me").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Anon\"}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void requesterAndStaffTalkThroughComments() throws Exception {
		Long ticketId = openTicket("owner@example.com");
		String path = "/tickets/" + ticketId + "/comments";

		mockMvc.perform(post(path).with(as("owner@example.com", "USER"))
						.contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"  Still broken  \"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.text").value("Still broken"))
				.andExpect(jsonPath("$.authorRole").value("USER"));
		mockMvc.perform(post(path).with(as("tech@example.com", "TECHNICIAN"))
						.contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"On my way\"}"))
				.andExpect(status().isCreated());

		mockMvc.perform(get(path).with(as("owner@example.com", "USER")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].text").value("Still broken"))
				.andExpect(jsonPath("$[1].text").value("On my way"));

		// Someone else's ticket stays invisible, and blank comments are rejected.
		mockMvc.perform(get(path).with(as("other@example.com", "USER"))).andExpect(status().isNotFound());
		mockMvc.perform(post(path).with(as("other@example.com", "USER"))
						.contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Hi\"}"))
				.andExpect(status().isNotFound());
		mockMvc.perform(post(path).with(as("owner@example.com", "USER"))
						.contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"  \"}"))
				.andExpect(status().isBadRequest());

		// A technician who commented has history, so the account must be disabled instead of deleted.
		mockMvc.perform(delete("/admin/users/" + techId).with(as("admin@example.com", "ADMIN")))
				.andExpect(status().isConflict());
	}

	@Test
	void disabledAccountsLoseAccessAndTheirTickets() throws Exception {
		Long workerId = usersRepository.save(
				new Users("Worker", "worker@example.com", passwordEncoder.encode("workerPass123"), Roles.TECHNICIAN)).getId();
		String bearer = login("worker@example.com", "workerPass123");
		Long ticketId = openTicket("owner@example.com");
		mockMvc.perform(put("/tickets/" + ticketId + "/assign").header("Authorization", bearer))
				.andExpect(status().isOk());

		String disable = "{\"disabled\":true}";
		mockMvc.perform(put("/admin/users/" + workerId + "/disabled").with(as("tech@example.com", "TECHNICIAN"))
						.contentType(MediaType.APPLICATION_JSON).content(disable))
				.andExpect(status().isForbidden());
		mockMvc.perform(put("/admin/users/" + adminId + "/disabled").with(as("admin@example.com", "ADMIN"))
						.contentType(MediaType.APPLICATION_JSON).content(disable))
				.andExpect(status().isBadRequest());
		mockMvc.perform(put("/admin/users/" + workerId + "/disabled").with(as("admin@example.com", "ADMIN"))
						.contentType(MediaType.APPLICATION_JSON).content(disable))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.disabled").value(true));

		// The unexpired token and new logins are refused, and the ticket went back to the queue.
		mockMvc.perform(get("/tickets").header("Authorization", bearer)).andExpect(status().isUnauthorized());
		mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\":\"worker@example.com\",\"password\":\"workerPass123\"}"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/tickets/" + ticketId).with(as("owner@example.com", "USER")))
				.andExpect(jsonPath("$.status").value("OPEN"))
				.andExpect(jsonPath("$.technicianId").doesNotExist());
		mockMvc.perform(put("/tickets/" + ticketId + "/assign").with(as("admin@example.com", "ADMIN"))
						.contentType(MediaType.APPLICATION_JSON).content("{\"technicianId\":" + workerId + "}"))
				.andExpect(status().isBadRequest());

		mockMvc.perform(put("/admin/users/" + workerId + "/disabled").with(as("admin@example.com", "ADMIN"))
						.contentType(MediaType.APPLICATION_JSON).content("{\"disabled\":false}"))
				.andExpect(status().isOk());
		mockMvc.perform(get("/tickets").header("Authorization", bearer)).andExpect(status().isOk());
	}

	@Test
	void everyoneCanChangeOwnPassword() throws Exception {
		usersRepository.save(new Users("Pat", "pat@example.com", passwordEncoder.encode("oldPass123"), Roles.USER));
		String bearer = login("pat@example.com", "oldPass123");

		mockMvc.perform(put("/users/me/password").header("Authorization", bearer)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"currentPassword\":\"wrongPass1\",\"newPassword\":\"newPass1234\"}"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(put("/users/me/password").header("Authorization", bearer)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"currentPassword\":\"oldPass123\",\"newPassword\":\"newPass1234\"}"))
				.andExpect(status().isNoContent());

		login("pat@example.com", "newPass1234");
		mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\":\"pat@example.com\",\"password\":\"oldPass123\"}"))
				.andExpect(status().isUnauthorized());
	}

	private String login(String email, String password) throws Exception {
		String body = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return "Bearer " + JsonPath.read(body, "$.accessToken");
	}

	private Long openTicket(String email) throws Exception {
		String body = mockMvc.perform(post("/tickets").with(as(email, "USER"))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"title\":\"Printer\",\"description\":\"Jammed\",\"priority\":\"LOW\"}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(body, "$.id")).longValue();
	}

	private Long save(String email, Roles role) {
		return usersRepository.save(new Users("Test", email, "unused-hash", role)).getId();
	}

	private RequestPostProcessor as(String email, String role) {
		return jwt().jwt(token -> token.subject(email)).authorities(() -> "ROLE_" + role);
	}
}
