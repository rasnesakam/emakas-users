package com.emakas.userService.cmdRunner;

import com.emakas.userService.model.*;
import com.emakas.userService.service.*;
import com.emakas.userService.shared.enums.AccessModifier;
import com.emakas.userService.shared.enums.PermissionScope;
import com.emakas.userService.shared.enums.PermissionTargetType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
public class InitializeRootVariables implements CommandLineRunner {
    private final UserService userService;
    private final TeamService teamService;
    private final ResourcePermissionService resourcePermissionService;
    private final PasswordEncoder passwordEncoder;
    private static final Logger logger = LoggerFactory.getLogger(InitializeRootVariables.class);
    private final ResourceService resourceService;
    private final String appDomainName;
    private final String appRedirectUri;
    private final String adminUsername;
    private final String adminPassword;
    private final Map<String, Resource> resourceMap;
    private final ApplicationService applicationService;
    private final TenantsService tenantsService;

    @Autowired
    public InitializeRootVariables(
            UserService userService,
            TeamService teamService,
            ResourcePermissionService resourcePermissionService,
            PasswordEncoder passwordEncoder,
            ResourceService resourceService,
            @Value("${app.domain}") String appDomainName,
            @Value("${app.redirect_uri}") String appRedirectUri,
            @Value("${app.bootstrap-admin.username:admin}") String adminUsername,
            @Value("${app.bootstrap-admin.password:}") String adminPassword,
            Map<String, Resource> resourceMap,
            ApplicationService applicationService, TenantsService tenantsService) {
        this.userService = userService;
        this.teamService = teamService;
        this.resourcePermissionService = resourcePermissionService;
        this.passwordEncoder = passwordEncoder;
        this.resourceService = resourceService;
        this.appDomainName = appDomainName;
        this.resourceMap = resourceMap;
        this.applicationService = applicationService;
        this.appRedirectUri = appRedirectUri;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
        this.tenantsService = tenantsService;
    }

    public Tenant createBaseTenant() {
        Tenant tenant = new Tenant();
        tenant.setName("Core Tenant");
        tenant.setDescription("Default Tenant");
        Tenant savedTenant = tenantsService.save(tenant);
        logger.info("Created default tenant with id: {}", savedTenant.getId());
        return savedTenant;
    }

    public void assignAdminToTenant(User user, Tenant tenant) {
        tenant.setOwnerId(user.getId());
        tenantsService.save(tenant);
    }

    public User createAdminUserIfNotExists(Tenant tenant) {
        Optional<User> user = userService.getByUserName(adminUsername);
        if (user.isEmpty()) {
            if (adminUsername.isBlank() || adminUsername.length() > 30) {
                throw new IllegalStateException("app.bootstrap-admin.username must contain 1 to 30 characters");
            }
            if (adminPassword.isBlank() || adminPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
                throw new IllegalStateException("Set app.bootstrap-admin.password to a non-blank password of at most 72 UTF-8 bytes");
            }
            User adminUser = new User();
            adminUser.setUserName(adminUsername);
            adminUser.setName("Admin");
            adminUser.setSurname("User");
            adminUser.setPassword(passwordEncoder.encode(adminPassword));
            adminUser.setTenant(tenant);
            adminUser = userService.save(adminUser);
            logger.info("Created admin user with username: {}", adminUser.getUserName());
            return adminUser;
        }
        return user.get();
    }

    public Application createFirstPartyAppIfNotExists(Tenant tenant) {
        Optional<Application> firstPartyApp = applicationService.getByUri(this.appDomainName);
        if (firstPartyApp.isEmpty()) {
            Application app = new Application();
            app.setName("First Party Application");
            app.setUri(this.appDomainName);
            app.setRedirectUri(this.appRedirectUri);
            app.setDescription("First party application. Manage account settings trough this application");
            app.setTenant(tenant);
            app = applicationService.save(app);
            logger.info("Created first party application with client id: {}", app.getId());
            return app;
        }
        return firstPartyApp.get();
    }

    public Team createCoreTeamIfNotExists(User lead, Tenant tenant) {
        Optional<Team> coreTeam = teamService.getByName("Core Team");
        if (coreTeam.isEmpty()) {
            Team team = new Team();
            team.setName("Core Team");
            team.setLead(lead);
            team.setTenant(tenant);
            return teamService.save(team);
        }
        return coreTeam.get();
    }

    public Collection<Resource> createDefaultResources(Tenant tenant) {
        Stream<Resource> resources = resourceMap.values().stream().peek(res -> res.setTenant(tenant));
        resources = resources.map(resourceService::save);
        return resources.collect(Collectors.toSet());
    }

    public void assignAdminPermissions(User user, Collection<Resource> resources) {
        resources.forEach(resource -> {
            ResourcePermission resourcePermission = new ResourcePermission();
            resourcePermission.setUser(user);
            resourcePermission.setPermissionTargetType(PermissionTargetType.USER);
            resourcePermission.setResource(resource);
            resourcePermission.setPermissionScope(PermissionScope.GLOBAL);
            resourcePermission.setAccessModifier(AccessModifier.READ_WRITE);
            logger.info(String.format("Assigning Role '%s' to user '%s'", resource.getUri(), user.getUserName()));
            resourcePermissionService.save(resourcePermission);
        });
    }

    public void assignAdminPermissionsToTeam(Team team, Collection<Resource> resources) {
        resources.parallelStream().forEach(resource -> {
            ResourcePermission resourcePermission = new ResourcePermission();
            resourcePermission.setTeam(team);
            resourcePermission.setPermissionTargetType(PermissionTargetType.TEAM);
            resourcePermission.setResource(resource);
            resourcePermission.setPermissionScope(PermissionScope.GLOBAL);
            resourcePermission.setAccessModifier(AccessModifier.READ_WRITE);
            resourcePermissionService.save(resourcePermission);
        });
    }

    @Override
    @Transactional
    public void run(String... args) {
        boolean initialized = applicationService.getByUri(appDomainName)
                .map(Application::getTenant)
                .map(Tenant::getOwnerId)
                .isPresent();
        if (initialized) {
            return;
        }

        Tenant tenant = userService.getByUserName(adminUsername)
                .map(User::getTenant)
                .orElseGet(this::createBaseTenant);
        logger.info("Creating Admin User");
        User admin = createAdminUserIfNotExists(tenant);
        logger.info("Creating Core Team");
        Team coreTeam = createCoreTeamIfNotExists(admin, tenant);
        logger.info("Creating Default Resources");
        Collection<Resource> appResources = createDefaultResources(tenant);
        logger.info("Creating first party App");
        Application app = createFirstPartyAppIfNotExists(tenant);
        logger.info("Assigning roles to admin user");
        assignAdminPermissions(admin, appResources);
        logger.info("Assigning admin as owner of the tenant: ".concat(tenant.getName()));
        assignAdminToTenant(admin, tenant);
    }
}
