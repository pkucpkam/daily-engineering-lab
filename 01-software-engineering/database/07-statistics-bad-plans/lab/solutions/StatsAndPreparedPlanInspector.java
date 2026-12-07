/**
 * Demonstrates how PostgreSQL estimates selectivity for correlated predicates
 * under naive independence vs extended dependency/MCV statistics.
 * Run standalone: java StatsAndPreparedPlanInspector.java
 */
public class StatsAndPreparedPlanInspector {

    public static void main(String[] args) {
        double pVn = 0.50;
        double pHcmc = 0.50;
        double naiveEstimate = pVn * pHcmc;
        double actualCorrelated = 0.50; // VN always implies HCMC in our dataset

        System.out.printf("Single-column independence est: %.1f%% (12,500 rows / 50k)%n", naiveEstimate * 100);
        System.out.printf("Extended MCV/dependency est  : %.1f%% (25,000 rows / 50k)%n", actualCorrelated * 100);
        System.out.println("Prepared statement threshold : PG builds 5 custom plans first; 6th+ switches to generic plan if avg(custom) >= generic.");
    }
}
