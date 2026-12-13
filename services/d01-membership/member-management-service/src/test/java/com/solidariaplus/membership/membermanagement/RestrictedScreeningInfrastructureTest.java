package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Topic ACLs and bucket protection as the environments are provisioned (ADR-081). */
class RestrictedScreeningInfrastructureTest {
    private static final Path REPOSITORY = Path.of(System.getProperty("contracts.dir", "../../../contracts"))
            .toAbsolutePath()
            .normalize()
            .getParent();
    private static final String TOPIC = "member-management.screening";

    private static List<String[]> records(String file) throws IOException {
        return Files.readAllLines(REPOSITORY.resolve(file)).stream()
                .filter(line -> !line.isBlank() && !line.startsWith("#"))
                .map(line -> line.trim().split("\\s+"))
                .toList();
    }

    @Test
    void onlyMs01WritesAndOnlyMs14ReadsTheScreeningTopic() throws IOException {
        List<String[]> onTopic = records("infra/messaging/kafka/acls.conf").stream()
                .filter(acl -> acl[2].equals("topic"))
                .filter(acl -> acl[4].equals("literal") ? acl[3].equals(TOPIC) : TOPIC.startsWith(acl[3]))
                .toList();

        assertThat(onTopic.stream().filter(acl -> acl[1].equals("Write")).map(acl -> acl[0]))
                .containsExactly("member-management-service");
        assertThat(onTopic.stream().filter(acl -> acl[1].equals("Read")).map(acl -> acl[0]))
                .containsExactly("ml-fraud-aml-service");
        assertThat(records("infra/messaging/kafka/users.conf").stream().map(user -> user[0]))
                .contains("member-management-service", "ml-fraud-aml-service");
        assertThat(records("infra/messaging/kafka/topics.conf").stream().map(topic -> topic[0]))
                .contains(TOPIC);
    }

    @Test
    void letsMs01WriteTheTopicOfMs02OnlyThroughTheNonProductionAcls() throws IOException {
        // In production only the owner of the topic (MS-02) writes it; MS-01 never does.
        assertThat(writersOfKycTopic("infra/messaging/kafka/acls.conf"))
                .containsExactly("smart-kyc-onboarding-service");
        assertThat(writersOfKycTopic("infra/messaging/kafka/acls.nonprod.conf"))
                .containsExactly("member-management-service");
    }

    private static List<String> writersOfKycTopic(String file) throws IOException {
        return records(file).stream()
                .filter(acl -> acl[1].equals("Write") && acl[3].equals("smart-kyc-onboarding.events"))
                .map(acl -> acl[0])
                .toList();
    }

    @ParameterizedTest
    @ValueSource(strings = {"qa", "prod"})
    void keepsTheListsInAPrivateBucketWithItsOwnKey(String environment) throws IOException {
        String main = Files.readString(REPOSITORY.resolve("infra/terraform/envs/" + environment + "/a1/main.tf"));
        String module = Files.readString(REPOSITORY.resolve("infra/terraform/modules/s3-bucket/main.tf"));

        assertThat(main)
                .contains("module \"restricted_lists_bucket\"")
                .contains("kms_key_arn = aws_kms_key.restricted_lists[0].arn");
        assertThat(module)
                .containsPattern("block_public_policy\\s+= true")
                .containsPattern("restrict_public_buckets\\s+= true")
                .contains("aws:kms");
    }
}
