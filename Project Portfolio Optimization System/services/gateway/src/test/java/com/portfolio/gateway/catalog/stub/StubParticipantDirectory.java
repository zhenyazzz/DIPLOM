package com.portfolio.gateway.catalog.stub;

import com.portfolio.gateway.catalog.model.ParticipantCard;
import com.portfolio.gateway.catalog.port.ParticipantDirectory;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("test")
public class StubParticipantDirectory implements ParticipantDirectory {

    @Override
    public Optional<ParticipantCard> findById(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        if (StubDomainProjectCatalog.OWNER_ID.equals(id)) {
            return Optional.of(new ParticipantCard(id, "System Admin"));
        }
        return Optional.of(new ParticipantCard(id, "User " + id));
    }
}
