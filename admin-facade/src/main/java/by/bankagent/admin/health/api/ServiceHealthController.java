package by.bankagent.admin.health.api;

import java.util.List;

import by.bankagent.admin.health.ServiceHealth;
import by.bankagent.admin.health.ServiceHealthProbe;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ServiceHealthController {

    private final ServiceHealthProbe probe;

    ServiceHealthController(ServiceHealthProbe probe) {
        this.probe = probe;
    }

    @GetMapping("/api/admin/v1/services/health")
    List<ServiceHealth> serviceHealth() {
        return probe.check();
    }
}
