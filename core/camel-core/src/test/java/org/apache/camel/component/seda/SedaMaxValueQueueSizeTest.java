/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.camel.component.seda;

import org.apache.camel.ContextTestSupport;
import org.apache.camel.ResolveEndpointFailedException;
import org.apache.camel.builder.RouteBuilder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Route-based regression tests for CAMEL-27896: startup-time interaction between size=Integer.MAX_VALUE and
 * customSize/getOrCreateQueue.
 * <p>
 * These tests cover the case where endpoints are configured via {@code createRouteBuilder()} (before context start),
 * exercising the {@code customSize} look-up path in {@link SedaComponent#getOrCreateQueue}.
 */
public class SedaMaxValueQueueSizeTest extends ContextTestSupport {

    /**
     * Regression for CAMEL-27896: when {@code from("seda:maxValFoo?size=2147483647")} is defined in
     * {@code createRouteBuilder()} (before context start), a later sizeless producer
     * ({@code template.sendBody("seda:maxValFoo", ...)}) must not throw {@link IllegalArgumentException}.
     * Before the fix, the sizeless endpoint looked up
     * {@code customSize} and found MAX_VALUE, which did not equal the unbounded queue's {@code ref.getSize() == null},
     * causing an IAE.
     */
    @Test
    public void testSizelessProducerJoinsMaxValueRouteQueue() {
        // The route was started from("seda:maxValFoo?size=2147483647") in createRouteBuilder().
        // A sizeless producer must join without IAE.
        template.sendBody("seda:maxValFoo", "hello");
    }

    /**
     * Regression for CAMEL-27896: when an explicit {@code size=2147483647} producer joins a bounded queue registered by
     * {@code from("seda:maxValBar?size=100")} in {@code createRouteBuilder()}, an {@link IllegalArgumentException} must
     * be thrown. Before the fix the check was skipped, silently reusing the bounded queue.
     */
    @Test
    public void testMaxValueProducerOnBoundedQueueThrows() {
        ResolveEndpointFailedException e = assertThrows(ResolveEndpointFailedException.class,
                () -> template.sendBody("seda:maxValBar?size=" + Integer.MAX_VALUE, "should fail"),
                "size=MAX_VALUE on an existing bounded-100 queue must throw");
        IllegalArgumentException cause = assertIsInstanceOf(IllegalArgumentException.class, e.getCause());
        assertTrue(cause.getMessage().contains("Cannot use existing queue"),
                "Exception message must mention 'Cannot use existing queue': " + cause.getMessage());
        assertTrue(cause.getMessage().contains("100"),
                "Exception message must report the real bounded size 100: " + cause.getMessage());
    }

    @Override
    protected RouteBuilder createRouteBuilder() {
        return new RouteBuilder() {
            @Override
            public void configure() {
                // Unbounded queue configured before context start (exercises customSize path).
                from("seda:maxValFoo?size=" + Integer.MAX_VALUE)
                        .routeId("maxValFoo")
                        .autoStartup(false)
                        .to("mock:maxValFoo");

                // Bounded queue configured before context start.
                from("seda:maxValBar?size=100")
                        .routeId("maxValBar")
                        .autoStartup(false)
                        .to("mock:maxValBar");
            }
        };
    }
}
