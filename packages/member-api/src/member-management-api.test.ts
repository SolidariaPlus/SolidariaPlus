import { AuthError, type FetchLike } from "@solidariaplus/auth";
import { describe, expect, it, vi } from "vitest";
import { MemberApiError, memberErrorMessage } from "./errors.js";
import { createMemberManagementApi } from "./member-management-api.js";

const member = {
  memberId: "m-1",
  memberNumber: "000001",
  bondType: "FAMILY_GROUP",
  status: "PENDING",
  admissionDate: null,
  certificateNumber: null,
  registeredAt: "2026-12-01T15:00:00Z",
  eligibility: {
    canTransact: false,
    canApplyForCredit: false,
    canVote: false,
    restrictions: ["PENDING"],
    effectiveAt: "2026-12-01T15:00:00Z",
  },
};

function apiAnswering(body: unknown, status = 200) {
  const fetch = vi.fn<FetchLike>(async () => new Response(JSON.stringify(body), { status }));
  return { fetch, api: createMemberManagementApi({ apiEndpoint: "https://app.test/api/", fetch }) };
}

function sentBody(fetch: ReturnType<typeof apiAnswering>["fetch"]) {
  return JSON.parse(String(fetch.mock.calls[0]?.[1]?.body)) as {
    variables: Record<string, unknown>;
  };
}

describe("member management API", () => {
  it("posts to the GraphQL path of MS-01 without cookies", async () => {
    const { api, fetch } = apiAnswering({ data: { me: member } });

    await api.getMyMembership();

    expect(fetch.mock.calls[0]?.[0]).toBe(
      "https://app.test/api/membership/member-management/graphql",
    );
    expect(fetch.mock.calls[0]?.[1]?.credentials).toBe("omit");
  });

  it("lists a page and pads the member number as MS-01 assigns it", async () => {
    const { api, fetch } = apiAnswering({
      data: {
        members: {
          totalCount: 1,
          pageInfo: { hasNextPage: false, endCursor: "c1" },
          edges: [{ node: member }],
        },
      },
    });

    const page = await api.listMembers({ memberNumber: "1", status: "PENDING" });

    expect(page.totalCount).toBe(1);
    expect(page.members[0]?.eligibility.restrictions).toEqual(["PENDING"]);
    expect(page.members[0]?.admissionDate).toBeUndefined();
    expect(sentBody(fetch).variables["filter"]).toEqual({
      status: "PENDING",
      memberNumber: "000001",
    });
  });

  it.each(["BOND_NOT_CERTIFIED", "MEMBER_NOT_FOUND"])("reports the code %s", async (code) => {
    const { api } = apiAnswering({ errors: [{ message: "x", extensions: { code } }] });

    const failure = await api.getMember("m-1").catch((error: unknown) => error);

    expect(failure).toBeInstanceOf(MemberApiError);
    expect((failure as MemberApiError).code).toBe(code);
  });

  it("names the rejected inputs", async () => {
    const { api } = apiAnswering({
      errors: [
        {
          message: "Invalid fields: input.certificateNumber, input.admissionDate",
          extensions: { code: "VALIDATION_FAILED" },
        },
      ],
    });

    const failure = await api
      .admitMember({ memberId: "m-1", certificateNumber: 1, admissionDate: "2026-01-02" })
      .catch((error: unknown) => error);

    expect((failure as MemberApiError).invalidFields).toEqual([
      "certificateNumber",
      "admissionDate",
    ]);
    expect(memberErrorMessage(failure)).toBe("Revisa los datos marcados e intenta de nuevo.");
  });

  it("lets the end of the session through", async () => {
    const fetch: FetchLike = async () => {
      throw new AuthError("session_expired");
    };
    const api = createMemberManagementApi({ apiEndpoint: "https://app.test/api", fetch });

    await expect(api.getMyMembership()).rejects.toBeInstanceOf(AuthError);
  });

  it("reports an unreachable service", async () => {
    const fetch: FetchLike = async () => {
      throw new TypeError("fetch failed");
    };
    const api = createMemberManagementApi({ apiEndpoint: "https://app.test/api", fetch });

    await expect(api.countMembers()).rejects.toMatchObject({ code: "network_error" });
  });
});
