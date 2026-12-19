package net.xuwu.aetherreforged.client.vfx;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.worldgen.lunar.StarCircuit;
import net.xuwu.aetherreforged.worldgen.lunar.DaylightDomeManager;
import static net.xuwu.aetherreforged.worldgen.lunar.StarCircuit.*;
import static java.lang.Math.*;

/** Analytic line work in city-local space. Each stroke has a narrow core and two feathered edges. */
public abstract class StarLightMesh {
    private static final double TAU = 2*PI;
    private static final int ICE=0x3de6ff, GOLD=0xffc65a, LILAC=0xbb64ff, MOON=0xe6faff;
    private static final Vec3 X=new Vec3(1,0,0), Y=new Vec3(0,1,0), Z=new Vec3(0,0,1);
    private static final Vec3 EYE=Vec3.atCenterOf(RIFT).add(0,1.22,0);
    private static final Vec3 JEWEL=new Vec3(0.5,39,-4.5);
    private final Vec3 eye;
    private final double now, t;

    protected StarLightMesh(Vec3 camera, double ticks) {
        eye=camera;
        now=ticks;
        t=(ticks%72000)/20;
    }
    protected abstract void vertex(Vec3 p, int rgb, float opacity);

    private void stroke(Vec3 a, Vec3 b, double width, int rgb, double power) {
        if (power<=0.001 || width<=0) return;
        Vec3 n=b.subtract(a).cross(eye.subtract(a)).normalize();
        if (n.lengthSqr()<0.5) return;
        Vec3 d=n.scale(width), h=d.scale(4.6);
        float alpha=(float)min(1,power);
        Vec3 am=a.subtract(d), ap=a.add(d), bm=b.subtract(d), bp=b.add(d);
        vertex(am,rgb,alpha); vertex(ap,rgb,alpha); vertex(bp,rgb,alpha); vertex(bm,rgb,alpha);
        float halo=alpha*0.39F;
        vertex(am,rgb,halo); vertex(bm,rgb,halo); vertex(b.subtract(h),rgb,0); vertex(a.subtract(h),rgb,0);
        vertex(ap,rgb,halo); vertex(bp,rgb,halo); vertex(b.add(h),rgb,0); vertex(a.add(h),rgb,0);
    }

    private void fan(Vec3 c, double scale, int rgb, double power) {
        Vec3 u=eye.subtract(c).cross(Y).normalize();
        if (u.lengthSqr()<0.5) u=X;
        Vec3 v=u.cross(eye.subtract(c)).normalize();
        for (int i=0;i<4;i++) {
            Vec3 d=i==0 ? u : i==1 ? v : u.add(v.scale(i==2 ? 1 : -1)).scale(0.32);
            stroke(c.subtract(d.scale(scale)),c.add(d.scale(scale)),scale*(i<2?0.037:0.022),rgb,power);
        }
    }

    private static Vec3 circle(Vec3 c, Vec3 u, Vec3 v, double r, double angle) {
        return c.add(u.scale(r*cos(angle))).add(v.scale(r*sin(angle)));
    }

    private void orbit(Vec3 c, Vec3 u, Vec3 v, double radius, double rotation, double w, int rgb, double power, int steps) {
        Vec3 a=circle(c,u,v,radius,rotation);
        for (int i=1;i<=steps;i++) {
            Vec3 b=circle(c,u,v,radius,rotation+TAU*i/steps);
            double intensity=i% (steps/4)==0 ? 0.18 : 0.42+0.58*pow((double)(i%(steps/4))/(steps/4),2);
            stroke(a,b,w,rgb,power*intensity);
            if (i%(steps/4)==0) fan(b, w*9, rgb, power);
            a=b;
        }
    }

    private void beam(Vec3 a, Vec3 b, double w, int color, double alpha) {
        stroke(a,b,w,color,alpha);
        double k=(t*0.72+abs(a.x)*0.11)%1;
        stroke(a.lerp(b,max(0,k-0.19)),a.lerp(b,k),w*1.35,MOON,alpha*0.7);
        fan(a.lerp(b,k),w*6,color,alpha);
    }

    private void arch(Vec3 a, Vec3 b, Vec3 lift, double w, int rgb, double alpha, double progress) {
        Vec3 prev=a;
        for (int i=1;i<=32;i++) {
            double f=i/32.0;
            if (f>progress) break;
            Vec3 p=a.lerp(b,f).add(lift.scale(4*f*(1-f)));
            double tail=(t*0.54+2-f)%1;
            stroke(prev,p,w,rgb,alpha*(0.6+0.4*sin(f*PI)));
            if (tail<0.20) stroke(prev,p,w*(1.55-6*tail),MOON,alpha*(1-5*tail));
            prev=p;
        }
    }

    public void city(StarCircuit state) {
        int mask=state.active();
        double age=state.openedAt()<0 ? 1000 : now-state.openedAt();
        if (eye.distanceToSqr(EYE)<64*64 || state.guideUntil()>now) {
            for (int i=0;i<3;i++) {
                if ((mask & (1<<i))!=0) continue;
                double a=TAU*i/3+t*(i==1 ? -0.56 : 0.41);
                Vec3 u=new Vec3(cos(a),0,sin(a)), v=Y.scale(0.78).add(Y.cross(u).scale(0.625));
                int color=i==1 ? GOLD : i==0 ? ICE : LILAC;
                orbit(EYE,u,v,1.63+0.19*i,t*(0.7+i*0.23),0.025,color,1,40);
                if (state.guideUntil()>now) {
                    double alpha=min(1,(state.guideUntil()-now)/30)*0.55;
                    Vec3 dest=Vec3.atCenterOf(NODES.get(i));
                    if (i==2) {
                        // Follow a real stair flight rather than pointing through the solid dais.
                        Vec3 landing=new Vec3(13.5,30.6,75.5), foot=new Vec3(13.5,14.6,58.5);
                        beam(EYE,landing,0.042,color,alpha);
                        beam(landing,foot,0.047,color,alpha);
                        beam(foot,dest,0.05,color,alpha);
                        fan(landing,0.58,color,alpha);
                    } else {
                        Vec3 turn=EYE.add(i==0?-8:8,1,-17);
                        beam(EYE,turn,0.042,color,alpha);
                        beam(turn,dest,0.058,color,alpha);
                        fan(turn,0.68,color,alpha);
                    }
                }
            }
            if (state.open() && age>=0 && age<50) {
                orbit(EYE,X,Z,1+age*0.16,t,0.08,GOLD,1-age/50,48);
                fan(EYE,3,ICE,1-age/50);
            }
        }
        if (eye.distanceToSqr(Vec3.atCenterOf(WEST))<52*52) mirrors(state);
        if (eye.distanceToSqr(Vec3.atCenterOf(POOL))<48*48) {
            Vec3 c=Vec3.atCenterOf(POOL);
            orbit(c,X,Z,1.42,t,0.023,state.poolWave()>0 ? LILAC : ICE,1,32);
            orbit(c.add(0,0.84,0),X,Y,0.43,-t,0.023,GOLD,0.88,8);
            fan(c.add(0,0.84,0),0.35,MOON,1);
            if (state.poolWave()>0) {
                double z=state.poolWave()==1?61:53;
                for (int s : new int[]{-1,1}) orbit(new Vec3(0.5+s*(z==61?4:3),13.08,z+0.5),X,Z,1.12,t,0.026,LILAC,0.92,24);
            }
        }
        for (int i=0;i<3;i++) if ((mask & (1<<i))!=0) {
            Vec3 c=Vec3.atCenterOf(NODES.get(i));
            if (i==2) {
                beam(c,EYE,0.111,ICE,0.9);
            } else {
                int color=i==0?ICE:GOLD;
                orbit(c.add(0,2,0),X,Z,2.6,t*0.74,0.065,color,1,32);
                beam(c,c.add(0,14,0),0.13,color,0.9);
                if (i==1 && eye.distanceToSqr(c)<52*52) {
                    for (int x : new int[]{-1,1}) for (int z : new int[]{-1,1}) {
                        Vec3 furnace=new Vec3(56.5+x*2.38,-4.5,-9.5+7*z);
                        orbit(furnace,Y,Z,0.46,t,0.023,GOLD,1,12);
                        beam(furnace,furnace.add(0,3.45,0),0.045,GOLD,0.92);
                        beam(furnace.add(0,3.45,0),c,0.073,GOLD,0.84);
                    }
                }
            }
        }
        if (!state.open()) return;
        double first=max(0,min(1,age/22)), second=max(0,min(1,(age-18)/28));
        Vec3 crown=EYE.add(0,23,0);
        for (int side=-1;side<=1;side++) {
            int rgb=side==0?GOLD:ICE;
            Vec3 junction=JEWEL.add(side*3,0,0);
            if (side!=0) arch(Vec3.atCenterOf(side<0?WEST:EAST).add(0,14,0),junction,
                    new Vec3(0,12,-5),0.14,rgb,0.96,first);
            else beam(JEWEL.add(0,-14,0),JEWEL,0.145,GOLD,first);
            arch(junction,crown,new Vec3(side*16,side==0?19:10,0),0.162,rgb,0.95,second);
            arch(crown,EYE,new Vec3(3*side,0,side==0?2:-1),0.081,rgb,0.73,max(0,(age-42)/12));
        }
        orbit(JEWEL,X,Z,5.6,t*0.4,0.11,GOLD,first,48);
        orbit(crown,X,Z,7.2,-t*0.6,0.12,ICE,second,48);
        fan(crown,3.5,GOLD,second);
    }

    private void mirrors(StarCircuit state) {
        int n=state.linked();
        Vec3 source=new Vec3(-55.5,31,-16.5);
        fan(source,1.1,MOON,1);
        beam(source,Vec3.atCenterOf(MIRRORS.get(0)),0.046,ICE,0.86);
        for (int i=0;i<4;i++) {
            Vec3 c=Vec3.atCenterOf(MIRRORS.get(i));
            Vec3 axis=Vec3.atLowerCornerOf(state.exit(i).getNormal());
            Vec3 u=abs(axis.y)>0.5?X:Y, v=axis.cross(u);
            int rgb=!state.cleared(PATROL)?LILAC:i<n?GOLD:ICE;
            // A bisecting mirror plane makes both the incoming ray and the selected exit legible.
            Vec3 incoming=i==0?Y.scale(-1):i==1?X.scale(-1):i==2?Y.scale(-1):Z;
            Vec3 across=incoming.cross(axis), diagonal=incoming.add(axis).normalize();
            orbit(c,across,diagonal,0.76,0,0.028,rgb,0.94,8);
            stroke(c.subtract(diagonal.scale(0.68)),c.add(diagonal.scale(0.68)),0.024,MOON,0.87);
            orbit(c,u,v,0.55,t+i,0.013,rgb,0.78,16);
            Vec3 tip=c.add(axis.scale(1.06));
            stroke(c,tip,0.039,rgb,1);
            for (int sign : new int[]{-1,1}) {
                Vec3 base=tip.subtract(axis.scale(0.3));
                stroke(tip,base.add(u.scale(0.18*sign)),0.035,rgb,1);
                stroke(tip,base.add(v.scale(0.18*sign)),0.035,rgb,1);
            }
            if (i==n) beam(c,c.add(axis.scale(2)),0.044,ICE,0.74);
            if (i>=n) continue;
            Vec3 end=i==3 ? c.add(0,23,0) : Vec3.atCenterOf(MIRRORS.get(i+1));
            beam(c,end,0.058,ICE,0.96);
            if (i==3) {
                orbit(end,Y,Z,0.65,t,0.035,GOLD,1,16);
                beam(end,Vec3.atCenterOf(WEST),0.065,GOLD,1);
            }
        }
    }

    private static Vec3 shell(Vec3 c, double angle, double latitude) {
        double y=sin(latitude), r=cos(latitude);
        return c.add(cos(angle)*r*DaylightDomeManager.RADIUS_X,
                y*(y<0?DaylightDomeManager.RADIUS_Y_DOWN:DaylightDomeManager.RADIUS_Y_UP),
                sin(angle)*r*DaylightDomeManager.RADIUS_Z);
    }

    public void dome(double alpha) {
        Vec3 c=Vec3.atLowerCornerOf(DOME).add(0.5,0,0.5);
        int SUN_IVORY = 0xfff8dc, SUN_AMBER = 0xf4a836;
        // Opposing streams follow the actual two half-ellipsoids in pure Solar/Daylight palette.
        for (int i=0;i<12;i++) {
            double theta=i*TAU/12;
            Vec3 a=shell(c,theta,-PI/2);
            for (int j=1;j<=28;j++) {
                double f=j/28.0;
                Vec3 b=shell(c,theta,PI*(f-0.5));
                double trail=(2+t*0.28+i/6.0-(i%2==0?f:1-f))%1;
                stroke(a,b,0.115,GOLD,alpha*0.43);
                if (trail<0.18) stroke(a,b,0.24-0.91*trail,SUN_IVORY,alpha*(1-trail/0.18));
                a=b;
            }
            Vec3 p=shell(c,theta,0);
            Vec3 tangent=new Vec3(-sin(theta),0,cos(theta));
            orbit(p,Y,tangent,3.5,t*0.18,0.115,GOLD,alpha,4);
            fan(p,1.5,SUN_IVORY,alpha);
        }
        for (int i=-2;i<=2;i++) {
            double latitude=i*0.49, phase=t*(i%2==0?0.24:-0.31);
            Vec3 a=shell(c,phase,latitude);
            for (int j=1;j<=72;j++) {
                Vec3 b=shell(c,phase+j*TAU/72,latitude);
                double k=(j%18)/18.0;
                stroke(a,b,i==0?0.18:0.116,i==0?GOLD:SUN_AMBER,alpha*(0.26+0.65*k*k));
                if (j%18==0) fan(b,1.8,SUN_IVORY,alpha);
                a=b;
            }
        }
        Vec3 top=c.add(0,DaylightDomeManager.RADIUS_Y_UP,0);
        orbit(top,X,Z,13,t*0.29,0.23,GOLD,alpha,48);
        orbit(top,X,Z,10,-t*0.33,0.14,SUN_IVORY,alpha,8);
    }

    public void guardian(Vec3 feet, boolean elite, boolean mage, boolean guarding, Vec3 look,
                         Vec3 start, Vec3 end, long impact) {
        int rgb=elite ? GOLD : mage ? LILAC : ICE;
        Vec3 c=feet.add(0,2.32,0);
        orbit(c,X,Z,elite?0.68:0.37,t,0.017,rgb,0.94,16);
        if (guarding) {
            Vec3 normal=look.multiply(1,0,1).normalize();
            Vec3 shield=feet.add(0,1.15,0).add(normal.scale(0.74));
            orbit(shield,Y,Y.cross(normal),1.19,t,0.044,GOLD,1,8);
            orbit(shield,Y,Y.cross(normal),0.86,-t,0.032,ICE,1,4);
            fan(shield,0.55,GOLD,1);
        }
        double age=now-impact;
        if (age < -19 || age >= 6) return;
        Vec3 axis=end.subtract(start).normalize();
        Vec3 u=axis.cross(abs(axis.y)>0.96 ? Z : Y).normalize(), v=u.cross(axis);
        double width=elite?0.38:0.19;
        double fade=age<0 ? 1 : 1-age/6;
        orbit(start.add(axis.scale(0.54)),u,v,width*1.8,t*3,0.025,rgb,fade,16);
        if (age<0) {
            beam(start,end,0.021,rgb,0.74);
            for (int i=0;i<3;i++) orbit(start.lerp(end,(t*0.94+i/3.0)%1),u,v,width,t,0.013,rgb,0.82,8);
        } else {
            stroke(start,end,width*0.8,rgb,fade);
            stroke(start,end,width*0.32,MOON,fade);
            fan(end,width*4,rgb,fade);
        }
    }
}
