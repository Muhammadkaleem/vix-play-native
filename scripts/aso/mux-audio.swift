// Puts an audio track (AAC .m4a) under a video (.mp4) without re-encoding either, using
// AVFoundation's passthrough export. Used by make-promo-videos.py for the promo music.
//
// Usage: swift mux-audio.swift VIDEO.mp4 AUDIO.m4a OUT.mp4
// The audio is cut to the video's length.
import AVFoundation
import Foundation

let args = CommandLine.arguments
guard args.count == 4 else {
    FileHandle.standardError.write("usage: mux-audio.swift VIDEO.mp4 AUDIO.m4a OUT.mp4\n".data(using: .utf8)!)
    exit(2)
}
let videoURL = URL(fileURLWithPath: args[1])
let audioURL = URL(fileURLWithPath: args[2])
let outURL = URL(fileURLWithPath: args[3])

func fail(_ message: String) -> Never {
    FileHandle.standardError.write("\(message)\n".data(using: .utf8)!)
    exit(1)
}

let done = DispatchSemaphore(value: 0)
Task {
    do {
        let video = AVURLAsset(url: videoURL)
        let audio = AVURLAsset(url: audioURL)
        guard let vTrack = try await video.loadTracks(withMediaType: .video).first else { fail("no video track") }
        guard let aTrack = try await audio.loadTracks(withMediaType: .audio).first else { fail("no audio track") }
        let duration = try await video.load(.duration)
        let audioDuration = try await audio.load(.duration)

        let comp = AVMutableComposition()
        let cv = comp.addMutableTrack(withMediaType: .video, preferredTrackID: kCMPersistentTrackID_Invalid)!
        try cv.insertTimeRange(CMTimeRange(start: .zero, duration: duration), of: vTrack, at: .zero)
        cv.preferredTransform = try await vTrack.load(.preferredTransform)
        let ca = comp.addMutableTrack(withMediaType: .audio, preferredTrackID: kCMPersistentTrackID_Invalid)!
        try ca.insertTimeRange(CMTimeRange(start: .zero, duration: CMTimeMinimum(duration, audioDuration)),
                               of: aTrack, at: .zero)

        try? FileManager.default.removeItem(at: outURL)
        guard let export = AVAssetExportSession(asset: comp, presetName: AVAssetExportPresetPassthrough) else {
            fail("can't create the export session")
        }
        try await export.export(to: outURL, as: .mp4)
        print("wrote \(outURL.path)")
    } catch {
        fail("mux failed: \(error)")
    }
    done.signal()
}
done.wait()
