package com.solidariaplus.membership.membermanagement.api.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidariaplus.membership.membermanagement.api.dto.AdmitMemberInput;
import com.solidariaplus.membership.membermanagement.api.dto.AssemblyMinutesInput;
import com.solidariaplus.membership.membermanagement.api.dto.ContactDetailsInput;
import com.solidariaplus.membership.membermanagement.api.dto.ExcludeMemberInput;
import com.solidariaplus.membership.membermanagement.api.dto.MemberFilter;
import com.solidariaplus.membership.membermanagement.api.dto.PaginationInput;
import com.solidariaplus.membership.membermanagement.api.dto.RegisterCandidateInput;
import com.solidariaplus.membership.membermanagement.api.dto.RequestWithdrawalInput;
import com.solidariaplus.membership.membermanagement.domain.model.AssemblyMinutes;
import graphql.schema.idl.SchemaParser;
import graphql.schema.idl.TypeDefinitionRegistry;
import java.io.File;
import java.lang.reflect.RecordComponent;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Every object and input type of the contract has exactly the fields of the record that carries it,
 * so nothing is missing and nothing beyond the contract can be returned or accepted.
 */
class SchemaConformanceTest {
    private static final File SCHEMA = Path.of(System.getProperty("contracts.dir", "../../../contracts"))
            .resolve("graphql/member-management.graphql")
            .toFile();

    private static final Map<String, Class<? extends Record>> OBJECTS = Map.ofEntries(
            Map.entry("Member", Views.MemberView.class),
            Map.entry("Eligibility", Views.EligibilityView.class),
            Map.entry("CertificateDownload", Views.CertificateDownload.class),
            Map.entry("AssemblyMinutes", AssemblyMinutes.class),
            Map.entry("RegisteredCandidate", Views.RegisteredCandidate.class),
            Map.entry("AdmittedMember", Views.AdmittedMember.class),
            Map.entry("SuspendedMember", Views.SuspendedMember.class),
            Map.entry("MembershipEndedResult", Views.MembershipEndedResult.class),
            Map.entry("RestrictedListUploadRequest", Views.RestrictedListUpload.class),
            Map.entry("Settlement", Views.SettlementView.class),
            Map.entry("MemberConnection", Views.MemberConnection.class),
            Map.entry("MemberEdge", Views.MemberEdge.class),
            Map.entry("PageInfo", Views.PageInfo.class));

    private static final Map<String, Class<? extends Record>> INPUTS = Map.of(
            "RegisterCandidateInput", RegisterCandidateInput.class,
            "AdmitMemberInput", AdmitMemberInput.class,
            "ExcludeMemberInput", ExcludeMemberInput.class,
            "RequestWithdrawalInput", RequestWithdrawalInput.class,
            "AssemblyMinutesInput", AssemblyMinutesInput.class,
            "ContactDetailsInput", ContactDetailsInput.class,
            "MemberFilter", MemberFilter.class,
            "PaginationInput", PaginationInput.class);

    private final TypeDefinitionRegistry contract = new SchemaParser().parse(SCHEMA);

    @Test
    void objectTypesMatchTheirViews() {
        List<String> types = contract.getTypes(graphql.language.ObjectTypeDefinition.class).stream()
                .map(graphql.language.ObjectTypeDefinition::getName)
                .filter(name -> !name.equals("Query") && !name.equals("Mutation"))
                .toList();

        assertThat(types).containsExactlyInAnyOrderElementsOf(OBJECTS.keySet());
        contract.getTypes(graphql.language.ObjectTypeDefinition.class).stream()
                .filter(type -> OBJECTS.containsKey(type.getName()))
                .forEach(type -> assertThat(components(OBJECTS.get(type.getName())))
                        .as(type.getName())
                        .containsExactlyInAnyOrderElementsOf(type.getFieldDefinitions().stream()
                                .map(field -> field.getName())
                                .toList()));
    }

    @Test
    void inputTypesMatchTheirRecords() {
        var inputs = contract.getTypes(graphql.language.InputObjectTypeDefinition.class);

        assertThat(inputs.stream().map(graphql.language.InputObjectTypeDefinition::getName))
                .containsExactlyInAnyOrderElementsOf(INPUTS.keySet());
        inputs.forEach(input -> assertThat(components(INPUTS.get(input.getName())))
                .as(input.getName())
                .containsExactlyInAnyOrderElementsOf(input.getInputValueDefinitions().stream()
                        .map(value -> value.getName())
                        .toList()));
    }

    private static List<String> components(Class<? extends Record> type) {
        return Arrays.stream(type.getRecordComponents())
                .map(RecordComponent::getName)
                .toList();
    }
}
