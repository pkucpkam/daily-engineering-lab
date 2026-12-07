package com.lab.conc;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;

import static org.assertj.core.api.Assertions.assertThat;

class DeadlockLabTest {

    @Test
    void lockOrderingPreventsDeadlockAndConservesTotalBalance() throws InterruptedException {
        var accA = new AccountTransferAndHazards.Account(10, 50_000);
        var accB = new AccountTransferAndHazards.Account(20, 50_000);
        CountDownLatch gate = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(4);

        for (int t = 0; t < 4; t++) {
            final boolean forward = (t % 2 == 0);
            new Thread(() -> {
                try {
                    gate.await();
                    for (int i = 0; i < 2_500; i++) {
                        if (forward) {
                            AccountTransferAndHazards.transferSafeLockOrdering(accA, accB, 2);
                        } else {
                            AccountTransferAndHazards.transferSafeLockOrdering(accB, accA, 2);
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            }).start();
        }

        gate.countDown();
        done.await();

        assertThat(accA.balance() + accB.balance()).isEqualTo(100_000);
    }

    @Test
    void tieBreakerHandlesEqualIdsSafely() {
        var acc1 = new AccountTransferAndHazards.Account(99, 1_000);
        var acc2 = new AccountTransferAndHazards.Account(99, 1_000);
        AccountTransferAndHazards.transferSafeLockOrdering(acc1, acc2, 300);
        AccountTransferAndHazards.transferSafeLockOrdering(acc2, acc1, 100);
        assertThat(acc1.balance()).isEqualTo(800);
        assertThat(acc2.balance()).isEqualTo(1_200);
    }

    @Test
    void lockstepLivelockProducesZeroSuccessesWhileMxBeanFindsNoDeadlock() throws InterruptedException {
        var outcome = AccountTransferAndHazards.simulateLockstepLivelock(100);
        assertThat(outcome.completedTransfers()).isEqualTo(0);
        assertThat(outcome.failedCollisions()).isEqualTo(200);
        assertThat(outcome.deadlockedThreadIds()).isNull();
    }

    @Test
    void tryLockWithJitterCompletesConcurrentBidirectionalTransfers() throws InterruptedException {
        var accA = new AccountTransferAndHazards.Account(1, 20_000);
        var accB = new AccountTransferAndHazards.Account(2, 20_000);
        CountDownLatch done = new CountDownLatch(2);

        Thread t1 = new Thread(() -> {
            try {
                for (int i = 0; i < 50; i++) {
                    assertThat(AccountTransferAndHazards.transferWithTryLockJitter(accA, accB, 10, 500)).isTrue();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                done.countDown();
            }
        });
        Thread t2 = new Thread(() -> {
            try {
                for (int i = 0; i < 50; i++) {
                    assertThat(AccountTransferAndHazards.transferWithTryLockJitter(accB, accA, 10, 500)).isTrue();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                done.countDown();
            }
        });

        t1.start();
        t2.start();
        done.await();
        assertThat(accA.balance() + accB.balance()).isEqualTo(40_000);
    }
}
