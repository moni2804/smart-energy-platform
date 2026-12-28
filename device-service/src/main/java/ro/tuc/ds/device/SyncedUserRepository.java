package ro.tuc.ds.device;
import java.util.UUID; import org.springframework.data.jpa.repository.JpaRepository;
public interface SyncedUserRepository extends JpaRepository<SyncedUser,UUID>{}
