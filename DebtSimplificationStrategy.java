
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface DebtSimplificationStrategy {

    List<DebtTransaction> simplifyDebts(
            Map<User, BigDecimal> netBalances
    );
}
