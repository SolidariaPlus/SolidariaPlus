package com.solidariaplus.membership.smartkyconboarding.api.graphql;

import java.util.List;

public record GraphQLKycFileConnection(List<Edge> edges, PageInfo pageInfo, int totalCount) {
    public record Edge(GraphQLKycFile node, String cursor) {}

    public record PageInfo(boolean hasNextPage, boolean hasPreviousPage, String startCursor, String endCursor) {}
}
