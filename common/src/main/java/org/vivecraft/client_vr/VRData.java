package org.vivecraft.client_vr;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.*;
import org.vivecraft.api.client.data.RenderPass;
import org.vivecraft.api.data.FBTMode;
import org.vivecraft.api.data.VRBodyPart;
import org.vivecraft.api.data.VRBodyPartData;
import org.vivecraft.api.data.VRPose;
import org.vivecraft.client.ClientVRPlayers;
import org.vivecraft.client.gui.screens.FBTCalibrationScreen;
import org.vivecraft.client_vr.provider.MCVR;
import org.vivecraft.client_vr.settings.VRSettings;
import org.vivecraft.common.api_impl.data.VRBodyPartDataImpl;
import org.vivecraft.common.api_impl.data.VRPoseImpl;
import org.vivecraft.common.utils.MathUtils;

import javax.annotation.Nullable;
import java.lang.Math;

public class VRData {
    // headset center
    public VRDevicePose hmd;
    // smoothed headset center
    public VRDevicePose center;

    // left eye
    public VRDevicePose eye0;
    // right eye
    public VRDevicePose eye1;
    // main controller aim
    public VRDevicePose c0;
    // offhand controller aim
    public VRDevicePose c1;
    // third person camera
    public VRDevicePose c2;

    // main controller hand
    public VRDevicePose h0;
    // offhand controller hand
    public VRDevicePose h1;

    // main controller telescope
    public VRDevicePose t0;
    // offhand controller telescope
    public VRDevicePose t1;

    // screenshot camera
    public VRDevicePose cam;

    // fbt trackers
    public VRDevicePose waist;
    public VRDevicePose foot_left;
    public VRDevicePose foot_right;
    public VRDevicePose knee_left;
    public VRDevicePose knee_right;
    public VRDevicePose elbow_left;
    public VRDevicePose elbow_right;

    public FBTMode fbtMode = FBTMode.ARMS_ONLY;

    // room origin, all VRDevicePose are relative to that
    public Vec3 origin;
    // room rotation rotated around the origin
    public float rotation_radians;
    // pose positions get scaled by that
    public float worldScale;

    // API pose object representing the data of this object
    private VRPose vrPose;

    private final Vector3f tmpV0 = new Vector3f();
    private final Vector3f tmpV1 = new Vector3f();
    private final Vector3f tmpV2 = new Vector3f();
    private final Vector3f tmpV3 = new Vector3f();
    private final Matrix4f tmpM0 = new Matrix4f();
    private final Matrix4f tmpM1 = new Matrix4f();
    private final Matrix3f tmpM3 = new Matrix3f();

    public VRData(Vec3 origin, float walkMul, float worldScale, float rotation) {
        this.hmd = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f());
        this.center = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f());
        this.eye0 = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f());
        this.eye1 = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f());
        this.c0 = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f());
        this.c1 = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f());
        this.c2 = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f());
        this.h0 = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f());
        this.h1 = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f());
        this.t0 = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f());
        this.t1 = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f());
        this.cam = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f());
        this.reuse(origin, walkMul, worldScale, rotation);
    }

    public void reuse(Vec3 origin, float walkMul, float worldScale, float rotation) {
        ClientDataHolderVR dataHolder = ClientDataHolderVR.getInstance();
        MCVR mcVR = dataHolder.vr;

        this.origin = origin;
        this.worldScale = worldScale;
        this.rotation_radians = rotation;
        this.vrPose = null;

        Vector3f hmd_raw = mcVR.getEyePosition(RenderPass.CENTER);
        Vector3f scaledPos = tmpV0.set(hmd_raw.x * walkMul, hmd_raw.y, hmd_raw.z * walkMul);
        Vector3f scaleOffset = tmpV1.set(scaledPos.x - hmd_raw.x, 0.0F, scaledPos.z - hmd_raw.z);

        // headset
        this.hmd.set(mcVR.hmdRotation, scaledPos, mcVR.getHmdVector());

        // smoothed headset, only when needed
        float smoothing = dataHolder.vrSettings.displayMirrorCenterSmooth;
        if (smoothing > 0.0F && (dataHolder.vrSettings.displayMirrorMode == VRSettings.MirrorMode.FIRST_PERSON ||
            (dataHolder.vrSettings.displayMirrorMode == VRSettings.MirrorMode.MIXED_REALITY &&
                dataHolder.vrSettings.mixedRealityUndistorted
            )
        ))
        {
            Matrix4f smoothedRotation = tmpM0.rotation(mcVR.hmdRotHistory.averageRotation(smoothing))
                .rotateY(this.rotation_radians).transpose();
            this.center.set(smoothedRotation,
                mcVR.hmdHistory.averagePosition(smoothing).add(scaleOffset, tmpV2),
                smoothedRotation.transformDirection(MathUtils.BACK, tmpV0));
        } else {
            this.center.set(mcVR.hmdRotation, scaledPos, mcVR.getHmdVector());
        }

        this.eye0.set(mcVR.getEyeRotation(RenderPass.LEFT),
            mcVR.getEyePosition(RenderPass.LEFT).add(scaleOffset, tmpV2),
            mcVR.getHmdVector());

        this.eye1.set(mcVR.getEyeRotation(RenderPass.RIGHT),
            mcVR.getEyePosition(RenderPass.RIGHT).add(scaleOffset, tmpV2),
            mcVR.getHmdVector());

        // controllers
        Vector3f mainAimSource = mcVR.getAimSource(0).add(scaleOffset, tmpV2);
        Vector3f offAimSource = mcVR.getAimSource(1).add(scaleOffset, tmpV3);
        this.c0.set(mcVR.getAimRotation(0), mainAimSource, mcVR.getAimVector(0));
        this.c1.set(mcVR.getAimRotation(1), offAimSource, mcVR.getAimVector(1));
        this.h0.set(mcVR.getHandRotation(0), mainAimSource, mcVR.getHandVector(0));
        this.h1.set(mcVR.getHandRotation(1), offAimSource, mcVR.getHandVector(1));

        // telescopes
        if (dataHolder.vrSettings.seated) {
            this.t0.set(this.eye0.matrix, this.eye0.pos, this.eye0.dir);
            this.t1.set(this.eye1.matrix, this.eye1.pos, this.eye1.dir);
        } else {
            Matrix4f scopeMain = this.getSmoothedRotation(0, 0.2F);
            Matrix4f scopeOff = this.getSmoothedRotation(1, 0.2F);
            this.t0.set(scopeMain,
                mainAimSource,
                scopeMain.transformDirection(MathUtils.BACK, tmpV0));
            this.t1.set(scopeOff,
                offAimSource,
                scopeOff.transformDirection(MathUtils.BACK, tmpV0));
        }

        // screenshot camera
        Matrix4f camRot = tmpM0.rotationY(-rotation)
            .mul(dataHolder.cameraTracker.getRotation().get(tmpM1));
        this.cam.set(camRot,
            dataHolder.cameraTracker.getRoomPosition(origin)
                .rotateY(-rotation).div(worldScale).add(scaleOffset, tmpV2),
            camRot.transformDirection(MathUtils.BACK, tmpV0));

        // third person camera
        if (mcVR.mrMovingCamActive) {
            this.c2.set(mcVR.getAimRotation(2),
                mcVR.getAimSource(2).add(scaleOffset, tmpV2),
                mcVR.getAimVector(2));
        } else {
            VRSettings vrsettings = dataHolder.vrSettings;
            tmpM1.set(vrsettings.vrFixedCamrotQuat);
            Vector3f pos = tmpV2.set(vrsettings.vrFixedCampos).add(scaleOffset);
            Vector3f dir = tmpM1.transformDirection(MathUtils.BACK, tmpV0);
            this.c2.set(tmpM1, pos, dir);
        }

        // fbt
        if (mcVR.hasFBT() && dataHolder.vrSettings.fbtCalibrated &&
            !(Minecraft.getInstance().screen instanceof FBTCalibrationScreen))
        {
            this.fbtMode = FBTMode.ARMS_LEGS;
            if (this.waist == null) { this.waist = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f()); }
            if (this.foot_left == null) { this.foot_left = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f()); }
            if (this.foot_right == null) { this.foot_right = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f()); }
            this.waist.set(mcVR.getAimRotation(MCVR.WAIST_TRACKER),
                mcVR.getAimSource(MCVR.WAIST_TRACKER).add(scaleOffset, tmpV2),
                mcVR.getAimVector(MCVR.WAIST_TRACKER));
            this.foot_left.set(mcVR.getAimRotation(MCVR.LEFT_FOOT_TRACKER),
                mcVR.getAimSource(MCVR.LEFT_FOOT_TRACKER).add(scaleOffset, tmpV2),
                mcVR.getAimVector(MCVR.LEFT_FOOT_TRACKER));
            this.foot_right.set(mcVR.getAimRotation(MCVR.RIGHT_FOOT_TRACKER),
                mcVR.getAimSource(MCVR.RIGHT_FOOT_TRACKER).add(scaleOffset, tmpV2),
                mcVR.getAimVector(MCVR.RIGHT_FOOT_TRACKER));
            if (mcVR.hasExtendedFBT() && dataHolder.vrSettings.fbtExtendedCalibrated) {
                this.fbtMode = FBTMode.WITH_JOINTS;
                if (this.knee_left == null) { this.knee_left = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f()); }
                if (this.knee_right == null) { this.knee_right = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f()); }
                if (this.elbow_left == null) { this.elbow_left = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f()); }
                if (this.elbow_right == null) { this.elbow_right = new VRDevicePose(this, new Matrix4f(), new Vector3f(), new Vector3f()); }
                this.knee_left.set(mcVR.getAimRotation(MCVR.LEFT_KNEE_TRACKER),
                    mcVR.getAimSource(MCVR.LEFT_KNEE_TRACKER).add(scaleOffset, tmpV2),
                    mcVR.getAimVector(MCVR.LEFT_KNEE_TRACKER));
                this.knee_right.set(mcVR.getAimRotation(MCVR.RIGHT_KNEE_TRACKER),
                    mcVR.getAimSource(MCVR.RIGHT_KNEE_TRACKER).add(scaleOffset, tmpV2),
                    mcVR.getAimVector(MCVR.RIGHT_KNEE_TRACKER));
                this.elbow_left.set(mcVR.getAimRotation(MCVR.LEFT_ELBOW_TRACKER),
                    mcVR.getAimSource(MCVR.LEFT_ELBOW_TRACKER).add(scaleOffset, tmpV2),
                    mcVR.getAimVector(MCVR.LEFT_ELBOW_TRACKER));
                this.elbow_right.set(mcVR.getAimRotation(MCVR.RIGHT_ELBOW_TRACKER),
                    mcVR.getAimSource(MCVR.RIGHT_ELBOW_TRACKER).add(scaleOffset, tmpV2),
                    mcVR.getAimVector(MCVR.RIGHT_ELBOW_TRACKER));
            } else {
                this.knee_left = null;
                this.knee_right = null;
                this.elbow_left = null;
                this.elbow_right = null;
            }
        } else {
            this.fbtMode = FBTMode.ARMS_ONLY;
            this.waist = null;
            this.foot_left = null;
            this.foot_right = null;
            this.knee_left = null;
            this.knee_right = null;
            this.elbow_left = null;
            this.elbow_right = null;
        }
    }

    /**
     * gets the smoothed rotation matrix of the specified controller
     *
     * @param c      controller to get
     * @param lenSec time period in seconds
     * @return smoothed rotation
     */
    private Matrix4f getSmoothedRotation(int c, float lenSec) {
        ClientDataHolderVR dataHolder = ClientDataHolderVR.getInstance();

        Vector3f forward = dataHolder.vr.controllerForwardHistory[c].averagePosition(lenSec);
        Vector3f up = dataHolder.vr.controllerUpHistory[c].averagePosition(lenSec);
        Vector3f right = forward.cross(up, tmpV0);

        return tmpM0.set(tmpM3.set(right, forward, up));
    }

    /**
     * @param c controller index
     * @return the device pose for the specified controller
     */
    public VRDevicePose getController(int c) {
        return c == 1 ? this.c1 : (c == 2 ? this.c2 : this.c0);
    }

    /**
     * @param c device index
     * @return the hand device pose for the specified device, if the specified device doesn't have a hand post the regular pose is returned
     */
    @Nullable
    public VRDevicePose getHand(int c) {
        return c > 1 ? getDevice(c) : c == 0 ? this.h0 : this.h1;
    }

    /**
     * @param d tracked device index
     * @return the device pose for the specified device, if the device is not available {@code null} is returned
     */
    @Nullable
    public VRDevicePose getDevice(int d) {
        return switch (d) {
            case MCVR.OFFHAND_CONTROLLER -> this.c1;
            case MCVR.CAMERA_TRACKER -> this.c2;
            case MCVR.WAIST_TRACKER -> this.waist;
            case MCVR.LEFT_FOOT_TRACKER -> this.foot_left;
            case MCVR.RIGHT_FOOT_TRACKER -> this.foot_right;
            case MCVR.LEFT_KNEE_TRACKER -> this.knee_left;
            case MCVR.RIGHT_KNEE_TRACKER -> this.knee_right;
            case MCVR.LEFT_ELBOW_TRACKER -> this.elbow_left;
            case MCVR.RIGHT_ELBOW_TRACKER -> this.elbow_right;
            default -> this.c0;
        };
    }

    /**
     * @param bodyPart BodyPart to get the data for
     * @return the device pose for the specified BodyPart, if the device is not available {@code null} is returned
     */
    @Nullable
    public VRDevicePose getBodyPart(VRBodyPart bodyPart) {
        return switch (bodyPart) {
            case MAIN_HAND -> this.c0;
            case OFF_HAND -> this.c1;
            case WAIST -> this.waist;
            case LEFT_FOOT -> this.foot_left;
            case RIGHT_FOOT -> this.foot_right;
            case LEFT_KNEE -> this.knee_left;
            case RIGHT_KNEE -> this.knee_right;
            case LEFT_ELBOW -> this.elbow_left;
            case RIGHT_ELBOW -> this.elbow_right;
            case HEAD -> this.hmd;
        };
    }

    /**
     * @return the device pose for the device that is used to aim
     */
    public VRDevicePose getAim() {
        return switch (ClientDataHolderVR.getInstance().vrSettings.aimDevice) {
            case CONTROLLER -> this.c0;
            case HMD -> this.hmd;
        };
    }

    /**
     * @return the yaw direction the player body is facing, in degrees
     */
    public float getBodyYaw() {
        return Mth.RAD_TO_DEG * getBodyYawRad();
    }

    /**
     * IMPORTANT!!! when changing this, also change {@link ClientVRPlayers.RotInfo#getBodyYawRad()}
     *
     * @return the yaw direction the player body is facing, in radians
     */
    public float getBodyYawRad() {
        if (ClientDataHolderVR.getInstance().vrSettings.seated) {
            // in seated use the head direction
            return this.hmd.getYawRad();
        } else if (this.fbtMode != FBTMode.ARMS_ONLY) {
            // use average of head and waist
            Vector3f dir = this.waist.getDirection().lerp(this.hmd.getDirection(), 0.5F);
            return (float) Math.atan2(-dir.x, dir.z);
        } else {
            if (!ClientDataHolderVR.getInstance().vr.isControllerTracking(0) ||
                !ClientDataHolderVR.getInstance().vr.isControllerTracking(1))
            {
                return this.hmd.getYawRad();
            }

            Vec3 headPos = this.hmd.getPosition();

            Vector3f c1Pos = MathUtils.subtractToVector3f(this.c1.getPosition(), headPos);
            Vector3f c0Pos = MathUtils.subtractToVector3f(this.c0.getPosition(), headPos);
            Vector3f head = this.hmd.getDirection();

            return MathUtils.bodyYawRad(c0Pos, c1Pos, head);
        }
    }

    /**
     * @return the yaw direction the players hands is facing, in degrees
     */
    public float getFacingYaw() {
        return Mth.RAD_TO_DEG * getFacingYawRad();
    }

    /**
     * @return the yaw direction the players hands is facing, in radians
     */
    public float getFacingYawRad() {
        if (ClientDataHolderVR.getInstance().vrSettings.seated) {
            return this.hmd.getYawRad();
        } else {
            Vector3f arms = MathUtils.subtractToVector3f(this.c1.getPosition(), this.c0.getPosition())
                .normalize().rotateY(-Mth.HALF_PI);
            // with reverseHands c0 is the left hand, not right
            if (ClientDataHolderVR.getInstance().vrSettings.reverseHands) {
                return (float) Math.atan2(arms.x, -arms.z);
            } else {
                return (float) Math.atan2(-arms.x, arms.z);
            }
        }
    }

    private Vector3f getHeadPivotOffset() {
        // scale pivot point with world scale, to prevent unwanted player movement
        return this.hmd.getMatrix()
            .transformPosition(new Vector3f(0.0F, -0.1F * this.worldScale, 0.1F * this.worldScale));
    }

    /**
     * estimates the head pivot
     *
     * @return estimated pivot point that the players head rotates around, in world space
     */
    public Vec3 getHeadPivot() {
        Vector3f headPivotOffset = getHeadPivotOffset();
        return this.hmd.getPosition().add(headPivotOffset.x, headPivotOffset.y, headPivotOffset.z);
    }

    /**
     * estimates the head pivot as a float Vector, is safe to use for VRData marked as {@code room}
     *
     * @return estimated pivot point that the players head rotates around.
     */
    public Vector3f getHeadPivotF() {
        return this.hmd.getPositionF().add(getHeadPivotOffset());
    }

    /**
     * calculates the head pivot estimation with the provided room origin and scale
     *
     * @param newOrigin     new room origin to use instead of the one linked to this VRData
     * @param newWorldScale new world scale to use instead of the one linked to this VRData
     * @return estimated pivot point that the players head rotates around, in world space
     */
    public Vec3 getNewHeadPivot(Vec3 newOrigin, float newWorldScale) {
        Vec3 newEye = this.hmd.getPosition().subtract(this.origin).add(newOrigin);
        // scale pivot point with world scale, to prevent unwanted player movement
        Vector3f headPivotOffset = this.hmd.getMatrix()
            .transformPosition(new Vector3f(0.0F, -0.1F * newWorldScale, 0.1F * newWorldScale));
        return newEye.add(headPivotOffset.x, headPivotOffset.y, headPivotOffset.z);
    }

    /**
     * @return estimated point that is behind the players back, in world space
     */
    public Vec3 getHeadRear() {
        Vec3 eye = this.hmd.getPosition();
        Vector3f headBackOffset = this.hmd.getMatrix()
            .transformPosition(new Vector3f(0.0F, -0.2F * this.worldScale, 0.2F * this.worldScale));
        return eye.add(headBackOffset.x, headBackOffset.y, headBackOffset.z);
    }

    /**
     * @param pass RenderPass to get the VRDevicePose for
     * @return VRDevicePose corresponding to that RenderPass, or HMD if no matching pose is available
     */
    public VRDevicePose getEye(RenderPass pass) {
        return switch (pass) {
            case CENTER -> this.center;
            case LEFT -> this.eye0;
            case RIGHT -> this.eye1;
            case THIRD -> this.c2;
            case SCOPER -> this.t0;
            case SCOPEL -> this.t1;
            case CAMERA -> this.cam;
            default -> this.hmd;
        };
    }

    /**
     * @return this data in a manner better-suited for the API
     */
    public VRPose asVRPose() {
        if (this.vrPose == null) {
            this.vrPose = new VRPoseImpl(
                this.hmd.asVRBodyPart(),
                this.c0.asVRBodyPart(),
                this.c1.asVRBodyPart(),
                getDataIfAvailable(this.foot_right, this.fbtMode.bodyPartAvailable(VRBodyPart.RIGHT_FOOT)),
                getDataIfAvailable(this.foot_left, this.fbtMode.bodyPartAvailable(VRBodyPart.LEFT_FOOT)),
                getDataIfAvailable(this.waist, this.fbtMode.bodyPartAvailable(VRBodyPart.WAIST)),
                getDataIfAvailable(this.knee_right, this.fbtMode.bodyPartAvailable(VRBodyPart.RIGHT_KNEE)),
                getDataIfAvailable(this.knee_left, this.fbtMode.bodyPartAvailable(VRBodyPart.LEFT_KNEE)),
                getDataIfAvailable(this.elbow_right, this.fbtMode.bodyPartAvailable(VRBodyPart.RIGHT_ELBOW)),
                getDataIfAvailable(this.elbow_left, this.fbtMode.bodyPartAvailable(VRBodyPart.LEFT_ELBOW)),
                ClientDataHolderVR.getInstance().vrSettings.seated,
                ClientDataHolderVR.getInstance().vrSettings.reverseHands,
                this.fbtMode
            );
        }
        return this.vrPose;
    }

    @Nullable
    private static VRBodyPartData getDataIfAvailable(VRDevicePose pose, boolean partAvailable) {
        return partAvailable ? pose.asVRBodyPart() : null;
    }

    @Override
    public String toString() {
        return """
            VRData:
                origin: %s
                rotation: %.2f
                scale: %.2f
                hmd: %s
                c0: %s
                c1: %s
                c2: %s
            """
            .formatted(
                this.origin,
                this.rotation_radians,
                this.worldScale,
                this.hmd,
                this.c0,
                this.c1,
                this.c2
            );
    }

    public class VRDevicePose {
        // link to the parent, holds the rotation, scale and origin
        private final VRData data;
        // in room position
        private Vector3f pos;
        // in room direction
        private Vector3f dir;
        // in room orientation
        private Matrix4f matrix;
        // scratch vectors for allocation-free computation
        private final Vector3f scratchV3a = new Vector3f();
        private final Vector3f scratchV3b = new Vector3f();
        private final Matrix4f scratchM4 = new Matrix4f();

        public VRDevicePose(VRData data, Matrix4fc matrix, Vector3fc pos, Vector3fc dir) {
            this.data = data;
            this.matrix = new Matrix4f(matrix);
            this.pos = new Vector3f(pos);
            this.dir = new Vector3f(dir);
        }

        public void set(Matrix4fc matrix, Vector3fc pos, Vector3fc dir) {
            this.matrix.set(matrix);
            this.pos.set(pos);
            this.dir.set(dir);
        }

        /**
         * @return position of this device in world space
         */
        public Vec3 getPosition() {
            scratchV3a.set(this.pos).mul(VRData.this.worldScale).rotateY(this.data.rotation_radians);
            return this.data.origin.add(scratchV3a.x, scratchV3a.y, scratchV3a.z);
        }

        /**
         * returns the world position as a float Vector, is safe to use for VRData marked as {@code room}
         *
         * @return position of this device in world space
         */
        public Vector3f getPositionF() {
            return new Vector3f(this.pos).mul(VRData.this.worldScale).rotateY(this.data.rotation_radians)
                .add((float) this.data.origin.x, (float) this.data.origin.y, (float) this.data.origin.z);
        }

        /**
         * calculates the difference between the current worldScale and the given {@code newWorldScale}
         * the result of this call is newPos - oldPos
         *
         * @param newWorldScale new world scale
         * @return returns the position offset from changed world scale
         */
        public Vector3f getScalePositionOffset(float newWorldScale) {
            scratchV3a.set(this.pos).mul(VRData.this.worldScale).rotateY(this.data.rotation_radians);
            scratchV3b.set(this.pos).mul(newWorldScale).rotateY(this.data.rotation_radians);
            return scratchV3b.sub(scratchV3a);
        }

        /**
         * @return direction of this device in world space
         */
        public Vector3f getDirection() {
            return scratchV3a.set(this.dir).rotateY(this.data.rotation_radians);
        }

        /**
         * transforms the device local vector {@code axis} to world space
         *
         * @param axis local vector to transform
         * @return {@code axis} transformed into world space
         */
        public Vector3f getCustomVector(Vector3fc axis) {
            return this.matrix.transformDirection(axis, new Vector3f())
                .rotateY(this.data.rotation_radians);
        }

        /**
         * @return yaw of the device in world space, in degrees
         */
        public float getYaw() {
            return Mth.RAD_TO_DEG * this.getYawRad();
        }

        /**
         * @return yaw of the device in world space, in radians
         */
        public float getYawRad() {
            Vector3f dir = this.getDirection();
            return (float) Math.atan2(-dir.x, dir.z);
        }

        /**
         * @return pitch of the device in world space, in degrees
         */
        public float getPitch() {
            return Mth.RAD_TO_DEG * this.getPitchRad();
        }

        /**
         * @return pitch of the device in world space, in radians
         */
        public float getPitchRad() {
            Vector3f dir = this.getDirection();
            return (float) Math.asin(dir.y / dir.length());
        }

        /**
         * @return roll of the device in world space, in degrees
         */
        public float getRoll() {
            return Mth.RAD_TO_DEG * this.getRollRad();
        }

        /**
         * @return pitch of the device in world space, in radians
         */
        public float getRollRad() {
            return (float) -Math.atan2(this.matrix.m01(), this.matrix.m11());
        }

        /**
         * @return pose matrix of the device in world space
         */
        public Matrix4f getMatrix() {
            return scratchM4.rotationY(VRData.this.rotation_radians).mul(this.matrix);
        }

        public VRBodyPartData asVRBodyPart() {
            return new VRBodyPartDataImpl(
                getPosition(),
                new Vec3(getDirection()),
                new Quaternionf().setFromUnnormalized(getMatrix())
            );
        }

        @Override
        public String toString() {
            return "Device: pos:" + this.getPosition() + ", dir: " + this.getDirection();
        }
    }
}
