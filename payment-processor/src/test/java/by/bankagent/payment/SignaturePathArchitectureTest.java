package by.bankagent.payment;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import by.bankagent.contracts.bankadapter.BankAdapterApi;
import by.bankagent.payment.intent.PaymentConfirmation;
import by.bankagent.payment.intent.infra.SignatureClient;
import com.tngtech.archunit.core.domain.JavaCall;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.properties.HasOwner;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import org.springframework.web.service.annotation.PostExchange;

/** A bank document is signed only by the OTP confirmation: no other class can reach the signature call. */
class SignaturePathArchitectureTest {

    private static final JavaClasses PRODUCTION = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("by.bankagent.payment");

    @Test
    void onlyTheConfirmationCallsTheSignatureClient() {
        noClasses()
                .that().doNotHaveFullyQualifiedName(PaymentConfirmation.class.getName())
                .should().callMethodWhere(JavaCall.Predicates.target(HasOwner.Predicates.With.owner(
                        JavaClass.Predicates.equivalentTo(SignatureClient.class))))
                .check(PRODUCTION);
    }

    @Test
    void onlyTheConfirmationAndTheClientFactoryDependOnTheSignatureClient() {
        noClasses()
                .that().doNotHaveFullyQualifiedName(PaymentConfirmation.class.getName())
                .and().doNotHaveSimpleName("IntentClientsConfiguration")
                .and().doNotHaveFullyQualifiedName(SignatureClient.class.getName())
                .should().dependOnClassesThat().haveFullyQualifiedName(SignatureClient.class.getName())
                .check(PRODUCTION);
    }

    @Test
    void signatureClientIsTheOnlyHttpClientThatPostsASignature() {
        List<String> signingClients = PRODUCTION.stream()
                .filter(JavaClass::isInterface)
                .filter(type -> Arrays.stream(type.reflect().getMethods())
                        .map(method -> method.getAnnotation(PostExchange.class))
                        .anyMatch(post -> post != null && post.value().equals(BankAdapterApi.PAYMENT_SIGNATURE)))
                .map(JavaClass::getName)
                .toList();

        assertThat(signingClients).containsExactly(SignatureClient.class.getName());
    }
}
