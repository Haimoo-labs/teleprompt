import XCTest
import AVFoundation
@testable import Kameraprompti

final class MediaTests: XCTestCase {
    private func image(_ frame: Int) throws -> CMSampleBuffer {
        var pixel: CVPixelBuffer?
        let attributes = [kCVPixelBufferIOSurfacePropertiesKey as String: [String: Any]()] as CFDictionary
        XCTAssertEqual(CVPixelBufferCreate(nil, 360, 640, kCVPixelFormatType_32BGRA, attributes, &pixel), 0)
        let buffer = try XCTUnwrap(pixel)
        CVPixelBufferLockBaseAddress(buffer, [])
        memset(try XCTUnwrap(CVPixelBufferGetBaseAddress(buffer)), frame % 2 == 0 ? 48 : 64, CVPixelBufferGetDataSize(buffer))
        CVPixelBufferUnlockBaseAddress(buffer, [])
        var format: CMVideoFormatDescription?
        CMVideoFormatDescriptionCreateForImageBuffer(allocator: nil, imageBuffer: buffer, formatDescriptionOut: &format)
        var timing = CMSampleTimingInfo(duration: CMTime(value: 1, timescale: 30),
            presentationTimeStamp: CMTime(value: Int64(frame), timescale: 30), decodeTimeStamp: .invalid)
        var output: CMSampleBuffer?
        CMSampleBufferCreateReadyWithImageBuffer(allocator: nil, imageBuffer: buffer,
            formatDescription: try XCTUnwrap(format), sampleTiming: &timing, sampleBufferOut: &output)
        return try XCTUnwrap(output)
    }

    private func tone(_ frame: Int) throws -> CMSampleBuffer {
        let format = try XCTUnwrap(AVAudioFormat(commonFormat: .pcmFormatInt16, sampleRate: 48000, channels: 1, interleaved: true))
        let pcm = try XCTUnwrap(AVAudioPCMBuffer(pcmFormat: format, frameCapacity: 1600))
        pcm.frameLength = 1600
        for i in 0..<1600 { pcm.int16ChannelData![0][i] = Int16(3000 * sin(Double(i) * .pi / 40)) }
        var timing = CMSampleTimingInfo(duration: CMTime(value: 1, timescale: 48000),
            presentationTimeStamp: CMTime(value: Int64(frame), timescale: 30), decodeTimeStamp: .invalid)
        var output: CMSampleBuffer?
        var bytes = 2
        CMSampleBufferCreate(allocator: nil, dataBuffer: nil, dataReady: false, makeDataReadyCallback: nil,
            refcon: nil, formatDescription: format.formatDescription, sampleCount: 1600,
            sampleTimingEntryCount: 1, sampleTimingArray: &timing, sampleSizeEntryCount: 1,
            sampleSizeArray: &bytes, sampleBufferOut: &output)
        let sample = try XCTUnwrap(output)
        XCTAssertEqual(CMSampleBufferSetDataBufferFromAudioBufferList(sample, blockBufferAllocator: nil,
            blockBufferMemoryAllocator: nil, flags: 0, bufferList: pcm.audioBufferList), noErr)
        CMSampleBufferSetDataReady(sample)
        return sample
    }

    func testSharedPCMAndMovie() async throws {
        let copy = SoundCopy()
        let input = try XCTUnwrap(copy.pcm(tone(0)))
        XCTAssertGreaterThan(SoundCopy.level(input), 0.02)
        let mono = try XCTUnwrap(AVAudioFormat(standardFormatWithSampleRate: 16000, channels: 1))
        XCTAssertGreaterThan(try XCTUnwrap(copy.convert(input, to: mono)).frameLength, 400)
        for interrupted in [false, true, false] {
            let id = UUID()
            let movie = try Movie(id: id) { _, issue in
                XCTAssertTrue(issue.isEmpty, issue)
            }
            for frame in 0..<36 {
                movie.append(try tone(frame), sound: true)
                movie.append(try image(frame), sound: false)
                try await Task.sleep(nanoseconds: 33_333_333)
            }
            XCTAssertTrue(movie.confirmed)
            let take: Take = await withCheckedContinuation { wait in
                movie.finish(interrupted: interrupted) { actual, take in
                    XCTAssertEqual(actual, id)
                    wait.resume(returning: take)
                }
            }
            XCTAssertEqual(movie.written[true], 36)
            XCTAssertEqual(movie.written[false], 36)
            XCTAssertEqual(take.warning != nil, interrupted, take.warning ?? "")
            let reopened = await Take.inspect(take.url, interrupted: false)
            XCTAssertEqual(reopened.warning != nil, interrupted)
            XCTAssertEqual(take.seconds, 1.2, accuracy: 0.1)
            let asset = AVURLAsset(url: take.url)
            let tracks = try await asset.load(.tracks)
            XCTAssertEqual(Set(tracks.map(\.mediaType)), [.video, .audio])
            for track in tracks {
                let range = try await track.load(.timeRange)
                XCTAssertEqual(range.duration.seconds, 1.2, accuracy: 0.1)
            }
            try FileManager.default.removeItem(at: take.url)
        }
    }
}
