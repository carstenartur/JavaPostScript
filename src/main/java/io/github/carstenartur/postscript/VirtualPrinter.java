// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript;

import java.util.Objects;

/**
 * Host identity for PLRM §8.2 serialnumber and Appendix C device queries.
 * Only interpreters configured with this instance share its counters.
 * The clock uses a fixed UTC offset in minutes. A null epoch selects the host clock.
 * Counts reflect started jobs and emitted sheets including copies, not debugger replays.
 */
public final class VirtualPrinter {
    public enum Runtime { JVM, JavaScript, WebAssembly }
    final String name;
    final int serial,offset;
    final Runtime runtime;
    private final Long fixedMillis;
    private final Object counters=new Object();
    private long jobs,pages;

    public VirtualPrinter(){
        this("JavaPostScript",0,0,null,Runtime.JVM);
    }

    public VirtualPrinter(String name,int serial,int offsetMinutes,Long epochMillis,Runtime runtime){
        if(name.isEmpty()||name.length()>64||serial<0||offsetMinutes < -1080||offsetMinutes>1080)
            throw new IllegalArgumentException("printer settings");
        for(int i=0;i<name.length();i++)if(name.charAt(i)<32||name.charAt(i)>126)
            throw new IllegalArgumentException("printer name must be printable ASCII");
        this.name=name;
        this.serial=serial;
        offset=offsetMinutes;
        fixedMillis=epochMillis;
        this.runtime=Objects.requireNonNull(runtime);
    }

    Job start(){
        synchronized(counters){
            return new Job(++jobs,pages,fixedMillis==null?System.currentTimeMillis():fixedMillis);
        }
    }

    final class Job {
        final long number,priorPages,millis;
        private int recorded;
        Job(long number,long priorPages,long millis){
            this.number=number;
            this.priorPages=priorPages;
            this.millis=millis;
        }
        void emitted(int count){
            synchronized(counters){
                if(count>recorded){
                    pages+=count-recorded;
                    recorded=count;
                }
            }
        }
    }
}
