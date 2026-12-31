package me.aap.fermata.auto;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.support.car.Car;
import android.support.car.CarConnectionCallback;
import android.support.car.hardware.CarSensorEvent;
import android.support.car.hardware.CarSensorManager;

import me.aap.utils.log.Log;

/**
 * Listens to the car: whether it says that no video may be shown now, which cars say while they are
 * being driven. A car that says nothing is taken as parked.
 */
final class DrivingWatch extends CarConnectionCallback
		implements CarSensorManager.OnSensorChangedListener {
	private final Runnable changed;
	private Car car;
	private CarSensorManager sensors;
	private boolean noVideo;
	private boolean brake;

	DrivingWatch(Context ctx, Runnable changed) {
		this.changed = changed;
		try {
			car = Car.createCar(ctx, this, new Handler(Looper.getMainLooper()));
			car.connect();
		} catch (Throwable err) {
			Log.e(err, "Failed to connect to the car's sensors");
		}
	}

	boolean isDriving() {
		return noVideo && !brake;
	}

	void close() {
		try {
			if (sensors != null) sensors.removeListener(this);
			if (car != null) car.disconnect();
		} catch (Throwable err) {
			Log.d(err);
		}
		sensors = null;
		car = null;
	}

	@Override
	public void onConnected(Car car) {
		try {
			sensors = car.getCarManager(CarSensorManager.class);
			listen(CarSensorManager.SENSOR_TYPE_DRIVING_STATUS);
			listen(CarSensorManager.SENSOR_TYPE_PARKING_BRAKE);
		} catch (Throwable err) {
			Log.e(err, "Failed to listen to the car's sensors");
		}
	}

	private void listen(int type) {
		try {
			if (sensors.isSensorSupported(type)) {
				sensors.addListener(this, type, CarSensorManager.SENSOR_RATE_NORMAL);
			} else {
				Log.i("The car has no sensor ", type);
			}
		} catch (Throwable err) {
			Log.e(err, "Failed to listen to the car's sensor ", type);
		}
	}

	@Override
	public void onDisconnected(Car car) {
		noVideo = brake = false;
		changed.run();
	}

	@Override
	public void onSensorChanged(CarSensorManager m, CarSensorEvent e) {
		if (e.sensorType == CarSensorManager.SENSOR_TYPE_DRIVING_STATUS) {
			noVideo = e.getDrivingStatusData().isVideoRestricted();
		} else if (e.sensorType == CarSensorManager.SENSOR_TYPE_PARKING_BRAKE) {
			brake = e.getParkingBrakeData().isEngaged;
		} else {
			return;
		}
		changed.run();
	}
}
