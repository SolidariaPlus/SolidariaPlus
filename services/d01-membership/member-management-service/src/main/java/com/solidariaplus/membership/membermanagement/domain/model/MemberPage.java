package com.solidariaplus.membership.membermanagement.domain.model;

import java.util.List;

public record MemberPage(List<Member> members, boolean hasNext, boolean hasPrevious, long totalCount) {}
