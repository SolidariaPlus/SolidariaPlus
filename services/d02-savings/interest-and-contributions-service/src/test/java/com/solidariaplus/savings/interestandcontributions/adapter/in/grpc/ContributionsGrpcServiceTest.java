package com.solidariaplus.savings.interestandcontributions.adapter.in.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.solidariaplus.savings.interestandcontributions.adapter.in.InboundAdapterTest;
import com.solidariaplus.savings.interestandcontributions.application.port.in.GetMemberDuesUseCase;
import com.solidariaplus.savings.interestandcontributions.contract.v1.ContributionsErrorCode;
import com.solidariaplus.savings.interestandcontributions.contract.v1.ContributionsErrorDetail;
import com.solidariaplus.savings.interestandcontributions.contract.v1.ContributionsServiceGrpc;
import com.solidariaplus.savings.interestandcontributions.contract.v1.GetOutstandingDuesRequest;
import com.solidariaplus.savings.interestandcontributions.contract.v1.OutstandingDues;
import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.arrears.ArrearsStatus;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import com.solidariaplus.savings.interestandcontributions.domain.dues.MinutesReference;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.protobuf.StatusProto;
import io.grpc.stub.MetadataUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
        properties = {
            InboundAdapterTest.INBOUND,
            "spring.grpc.server.port=0",
            "spring.kafka.listener.auto-startup=false"
        })
class ContributionsGrpcServiceTest extends InboundAdapterTest {

    private static final UUID MEMBER = new UUID(0, 1);

    private static final int PORT = freePort();

    @DynamicPropertySource
    static void grpcPort(DynamicPropertyRegistry registry) {
        registry.add("spring.grpc.server.port", () -> PORT);
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private ManagedChannel channel;

    @BeforeEach
    void connect() {
        channel = ManagedChannelBuilder.forAddress("localhost", PORT)
                .usePlaintext()
                .build();
        when(jwtDecoder.decode("service")).thenReturn(token(Map.of("sub", "ms-08", "scope", "solidaria.internal")));
        when(jwtDecoder.decode("user")).thenReturn(user("TELLER", MEMBER.toString()));
    }

    @AfterEach
    void disconnect() {
        channel.shutdownNow();
    }

    private OutstandingDues call(String memberId) {
        Metadata headers = new Metadata();
        headers.put(Metadata.Key.of("Authorization", Metadata.ASCII_STRING_MARSHALLER), "Bearer service");
        headers.put(Metadata.Key.of("X-User-Token", Metadata.ASCII_STRING_MARSHALLER), "user");
        return ContributionsServiceGrpc.newBlockingStub(channel)
                .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
                .getOutstandingDues(GetOutstandingDuesRequest.newBuilder()
                        .setMemberId(memberId)
                        .build());
    }

    private static void assertFails(Runnable call, Status.Code status, ContributionsErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
            assertThat(e.getStatus().getCode()).isEqualTo(status);
            try {
                assertThat(StatusProto.fromThrowable(e)
                                .getDetails(0)
                                .unpack(ContributionsErrorDetail.class)
                                .getCode())
                        .isEqualTo(code);
            } catch (com.google.protobuf.InvalidProtocolBufferException broken) {
                throw new AssertionError(broken);
            }
        });
    }

    @Test
    void returnsTheOutstandingDues() {
        LocalDate date = LocalDate.of(2027, 3, 1);
        Due due = Due.extraordinary(
                UUID.randomUUID(), MEMBER, MoneyCents.of(500), date, new MinutesReference("ASM-1", date));
        when(memberDues.get(MEMBER))
                .thenReturn(new GetMemberDuesUseCase.MemberDues(
                        List.of(due), MoneyCents.of(500), ArrearsStatus.clear(MEMBER)));

        OutstandingDues response = call(MEMBER.toString());

        assertThat(response.getTotalOutstandingCents()).isEqualTo(500);
        assertThat(response.getDues(0).getPeriod()).isEqualTo("ASM-1");
        assertThat(response.getDues(0).getDueDate()).isEqualTo("2027-03-01");
    }

    @Test
    void reportsTheErrorCodesOfTheContract() {
        when(memberDues.get(MEMBER))
                .thenThrow(new DomainException(DomainException.Code.MEMBER_NOT_FOUND, "Unknown member"));

        assertFails(
                () -> call(MEMBER.toString()),
                Status.Code.NOT_FOUND,
                ContributionsErrorCode.CONTRIBUTIONS_ERROR_CODE_MEMBER_NOT_FOUND);
        assertFails(
                () -> call("nobody"),
                Status.Code.INVALID_ARGUMENT,
                ContributionsErrorCode.CONTRIBUTIONS_ERROR_CODE_VALIDATION_FAILED);
    }
}
