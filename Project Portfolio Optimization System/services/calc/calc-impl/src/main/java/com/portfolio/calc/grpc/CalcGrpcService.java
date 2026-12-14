package com.portfolio.calc.grpc;

import com.portfolio.calc.binary.BinaryOptimizer;
import com.portfolio.calc.saw.SawScorer;
import com.portfolio.contracts.calc.BinaryItem;
import com.portfolio.contracts.calc.BinaryLink;
import com.portfolio.contracts.calc.CalcServiceGrpc;
import com.portfolio.contracts.calc.OptimizeBinaryRequest;
import com.portfolio.contracts.calc.OptimizeBinaryResponse;
import com.portfolio.contracts.calc.SawRequest;
import com.portfolio.contracts.calc.SawResponse;
import com.portfolio.contracts.calc.SawScore;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class CalcGrpcService extends CalcServiceGrpc.CalcServiceImplBase {

    @Override
    public void scoreSaw(SawRequest request, StreamObserver<SawResponse> responseObserver) {
        try {
            List<SawScorer.Criterion> criteria = request.getCriteriaList().stream()
                    .map(item -> new SawScorer.Criterion(item.getCode(), item.getDirection(), item.getWeight()))
                    .toList();
            List<SawScorer.Alternative> alternatives = request.getAlternativesList().stream()
                    .map(item -> new SawScorer.Alternative(item.getId(), item.getValuesList()))
                    .toList();
            SawResponse.Builder response = SawResponse.newBuilder();
            for (SawScorer.Score score : SawScorer.score(criteria, alternatives)) {
                SawScore.Builder row = SawScore.newBuilder()
                        .setId(score.id())
                        .setScore(score.total().toPlainString());
                score.contributions().forEach(contribution -> row.addContributions(contribution.toPlainString()));
                response.addScores(row);
            }
            responseObserver.onNext(response.build());
            responseObserver.onCompleted();
        } catch (IllegalArgumentException ex) {
            responseObserver.onError(Status.INVALID_ARGUMENT.withDescription(ex.getMessage()).asRuntimeException());
        }
    }

    @Override
    public void optimizeBinary(OptimizeBinaryRequest request, StreamObserver<OptimizeBinaryResponse> responseObserver) {
        try {
            List<BinaryOptimizer.Item> items = new ArrayList<>();
            for (BinaryItem item : request.getItemsList()) {
                items.add(new BinaryOptimizer.Item(
                        item.getId(),
                        decimal(item.getScore(), "score"),
                        decimal(item.getCost(), "cost"),
                        item.getMandatory(),
                        item.getForbidden()));
            }
            List<BinaryOptimizer.Link> links = new ArrayList<>();
            for (BinaryLink link : request.getLinksList()) {
                links.add(new BinaryOptimizer.Link(link.getFromId(), link.getToId(), link.getLinkType()));
            }
            Integer maxProjects = request.hasMaxProjects() ? request.getMaxProjects() : null;
            BinaryOptimizer.Result result = BinaryOptimizer.optimize(
                    decimal(request.getBudget(), "budget"), items, maxProjects, links);
            responseObserver.onNext(OptimizeBinaryResponse.newBuilder()
                    .setStatus(result.status())
                    .setObjective(result.objective().toPlainString())
                    .setBudgetUsed(result.budgetUsed().toPlainString())
                    .addAllSelectedIds(result.selectedIds())
                    .build());
            responseObserver.onCompleted();
        } catch (IllegalArgumentException ex) {
            responseObserver.onError(Status.INVALID_ARGUMENT.withDescription(ex.getMessage()).asRuntimeException());
        }
    }

    private static BigDecimal decimal(String raw, String name) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(name + " is not a decimal");
        }
    }
}
