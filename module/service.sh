#!/system/bin/sh

until [ "$(getprop sys.boot_completed)" = "1" ]; do
  sleep 2
done

# Google Sounds needs READ_MEDIA_AUDIO to list and copy the user's sound files.
pm grant com.google.android.soundpicker android.permission.READ_MEDIA_AUDIO 2>/dev/null
